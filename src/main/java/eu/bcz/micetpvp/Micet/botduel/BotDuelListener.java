package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.bcz.micetpvp.Micet.listener.MatchRequeueListener;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.util.Locale;
import java.util.UUID;

public class BotDuelListener implements Listener, PluginMessageListener {

    private static final String CHANNEL = "MineralBot";
    private static final String SUB_CHANNEL_BOT_DUEL_FAILED = "BotDuelFailed";
    private static final String SUB_CHANNEL_BOT_REPAIR_MATCH_ENTITIES = "BotRepairMatchEntities";

    private final BotDuelHandler handler = BotDuelHandler.getInstance();

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotLogin(PlayerLoginEvent event) {
        Player joiningBot = event.getPlayer();
        PendingBotDuel pendingDuel = handler.matchPendingDuelByBotName(joiningBot.getName());
        if (pendingDuel == null) {
            return;
        }

        BotSkin.forDifficulty(pendingDuel.getDifficulty()).apply(joiningBot);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotJoin(PlayerJoinEvent event) {
        Player joiningBot = event.getPlayer();

        PendingBotDuel pendingDuel = handler.matchPendingDuelByBotName(joiningBot.getName());
        if (pendingDuel == null) {
            return;
        }

        handler.grantAntiCheatBypass(joiningBot);

        UUID botUuid = joiningBot.getUniqueId();
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            Player bot = Bukkit.getPlayer(botUuid);
            if (bot == null || !bot.isOnline()) {
                MicetPvP.getInstance().getLogger().warning("Bot joined but disconnected before duel bootstrap. token="
                        + pendingDuel.getRequestToken());
                return;
            }

            UUID pendingPlayerUuid = pendingDuel.getPlayerUuid();
            Player player = pendingPlayerUuid == null ? null : Bukkit.getPlayer(pendingPlayerUuid);

            if (player == null || !player.isOnline() || player.equals(bot)) {
                if (pendingPlayerUuid != null) {
                    handler.consumePendingDuel(pendingPlayerUuid);
                }
                bot.kickPlayer(ChatColor.RED + "No pending duel request found.");
                return;
            }

            PendingBotDuel currentPending = handler.getPendingDuel(player.getUniqueId());
            if (currentPending == null
                    || !currentPending.getRequestToken().equalsIgnoreCase(pendingDuel.getRequestToken())) {
                bot.kickPlayer(ChatColor.RED + "No pending duel request found.");
                return;
            }

            PendingBotDuel consumedDuel = handler.consumePendingDuel(player.getUniqueId());
            if (consumedDuel == null
                    || !consumedDuel.getRequestToken().equalsIgnoreCase(pendingDuel.getRequestToken())) {
                bot.kickPlayer(ChatColor.RED + "No pending duel request found.");
                return;
            }

            boolean success = handler.startBotMatch(player, bot, consumedDuel);
            if (success) {
                player.sendMessage(ChatColor.AQUA + "Bot duel started! Fight against " + bot.getName() + "!");
                sendBotDuelStarted(player, bot, consumedDuel);
            } else {
                bot.kickPlayer(ChatColor.RED + "Failed to start bot duel.");
            }
        }, 20L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        handler.revokeAntiCheatBypass(player);

        if (handler.isBotInMatch(uuid)) {
            handler.cleanupBotMatch(uuid);
            return;
        }

        handler.consumePendingDuel(uuid);
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        Match match = event.getMatch();

        for (MatchTeam team : match.getTeams()) {
            for (UUID memberUuid : team.getAllMembers()) {
                if (handler.isBotInMatch(memberUuid)) {
                    registerBotRequeueData(memberUuid);

                    Player botAtEnd = Bukkit.getPlayer(memberUuid);
                    String botName = botAtEnd == null ? "Bot" : botAtEnd.getName();
                    UUID targetUuid = handler.getBotTarget(memberUuid);

                    Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
                        sendBotGoodGame(targetUuid, botName);

                        Player bot = Bukkit.getPlayer(memberUuid);
                        if (bot != null) {
                            sendBotDisconnect(bot);
                            bot.kickPlayer(ChatColor.YELLOW + "Match ended.");
                        }
                        handler.cleanupBotMatch(memberUuid);
                    }, 20L);
                }
            }
        }
    }

    private void sendBotGoodGame(UUID targetUuid, String botName) {
        Player target = targetUuid == null ? null : Bukkit.getPlayer(targetUuid);
        if (target == null || !target.isOnline()) {
            return;
        }

        String senderName = botName == null || botName.isEmpty() ? "Bot" : botName;
        target.sendMessage(ChatColor.GRAY + "[" + senderName + " -> You] " + ChatColor.WHITE + "Match ended. GG!");
    }

    private void registerBotRequeueData(UUID botUuid) {
        PendingBotDuel activeDuel = handler.getActiveDuel(botUuid);
        if (activeDuel == null || activeDuel.getPlayerUuid() == null) {
            return;
        }

        KitType kitType = KitType.byId(activeDuel.getKitTypeId());
        if (kitType == null) {
            return;
        }

        MatchRequeueListener.pushBotDuelData(
                activeDuel.getPlayerUuid(),
                kitType,
                activeDuel.getDifficulty(),
                activeDuel.getLatencyMillis()
        );
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel)) {
            return;
        }

        ByteArrayDataInput in = ByteStreams.newDataInput(message);
        try {
            String subChannel = in.readUTF();
            if (SUB_CHANNEL_BOT_DUEL_FAILED.equals(subChannel)) {
                handleBotDuelFailed(in);
            } else if (SUB_CHANNEL_BOT_REPAIR_MATCH_ENTITIES.equals(subChannel)) {
                handleBotRepairMatchEntities(in);
            }
        } catch (Exception e) {
            MicetPvP.getInstance().getLogger().warning("Failed to parse MineralBot plugin message: " + e);
        }
    }

    private void handleBotDuelFailed(ByteArrayDataInput in) {
        UUID playerUuid = UUID.fromString(in.readUTF());
        String requestToken = in.readUTF();
        String reason = in.readUTF();
        String detail = in.readUTF();

        boolean cleared = handler.failPendingDuel(
                playerUuid,
                requestToken,
                ChatColor.RED + "Bot duel failed to start ("
                        + formatReason(reason)
                        + "). Please try again."
        );

        if (cleared) {
            MicetPvP.getInstance().getLogger().warning("Bot duel startup failed for player "
                    + playerUuid + " token=" + requestToken + " reason=" + reason + " detail=" + detail);
        }
    }

    private void handleBotRepairMatchEntities(ByteArrayDataInput in) {
        UUID playerUuid = UUID.fromString(in.readUTF());
        String requestToken = in.readUTF();
        String reason = in.readUTF();

        Player player = Bukkit.getPlayer(playerUuid);
        if (player == null || !player.isOnline()) {
            return;
        }

        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || !handler.isBotMatch(match)) {
            return;
        }

        MatchState state = match.getState();
        if (state != MatchState.COUNTDOWN && state != MatchState.IN_PROGRESS) {
            return;
        }

        EntitySyncUtils.repairMatchParticipants(match);
        MicetPvP.getInstance().getLogger().info("Repaired bot match entities for player "
                + playerUuid + " token=" + requestToken + " reason=" + reason);
    }

    private void sendBotDuelStarted(Player player, Player bot, PendingBotDuel pendingDuel) {
        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDuelStarted");
            out.writeUTF(player.getUniqueId().toString());
            out.writeUTF(bot.getUniqueId().toString());
            out.writeUTF(pendingDuel.getKitTypeId());
            out.writeUTF(pendingDuel.getDifficulty().getId());
            out.writeUTF(pendingDuel.getRequestToken());
            player.sendPluginMessage(MicetPvP.getInstance(), CHANNEL, out.toByteArray());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void sendBotDisconnect(Player bot) {
        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDisconnect");
            out.writeUTF(bot.getUniqueId().toString());
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.sendPluginMessage(MicetPvP.getInstance(), CHANNEL, out.toByteArray());
                break;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String formatReason(String reason) {
        if (reason == null || reason.isEmpty()) {
            return "unknown";
        }

        return reason.replace('-', ' ').replace('_', ' ').toLowerCase(Locale.ROOT);
    }
}
