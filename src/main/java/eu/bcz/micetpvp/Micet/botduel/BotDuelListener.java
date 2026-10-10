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
import eu.bcz.micetpvp.party.event.PartyDisbandEvent;
import eu.bcz.micetpvp.party.event.PartyMemberJoinEvent;
import eu.bcz.micetpvp.party.event.PartyMemberKickEvent;
import eu.bcz.micetpvp.party.event.PartyMemberLeaveEvent;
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

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class BotDuelListener implements Listener, PluginMessageListener {

    private static final String CHANNEL = "MineralBot";
    private static final String SUB_CHANNEL_BOT_DUEL_FAILED = "BotDuelFailed";
    private static final String SUB_CHANNEL_BOT_REPAIR_MATCH_ENTITIES = "BotRepairMatchEntities";

    private final BotDuelHandler handler = BotDuelHandler.getInstance();
    private BotIdentityBridge identityBridge;

    public void initializeIdentityBridge() { this.identityBridge = new BotIdentityBridge(); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotLogin(PlayerLoginEvent event) {
        Player joiningBot = event.getPlayer();
        PendingBotDuel pendingDuel = handler.matchPendingDuelByBotName(joiningBot.getName());
        if (pendingDuel == null) {
            return;
        }

        if (event.getResult() != PlayerLoginEvent.Result.ALLOWED) {
            return;
        }
        if (!BotIdentityBridge.authenticate(pendingDuel, joiningBot)) {
            event.disallow(PlayerLoginEvent.Result.KICK_OTHER, ChatColor.RED + "Bot does not match an authenticated pending request.");
            return;
        }
        handler.grantAntiCheatBypass(joiningBot);
        BotSkin.forDifficulty(pendingDuel.getDifficulty()).apply(joiningBot);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBotLoginResult(PlayerLoginEvent event) {
        if (event.getResult() != PlayerLoginEvent.Result.ALLOWED) {
            handler.revokeAntiCheatBypass(event.getPlayer());
            BotIdentityBridge.release(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotJoin(PlayerJoinEvent event) {
        Player joiningBot = event.getPlayer();

        PendingBotDuel pendingDuel = handler.matchPendingDuelByBotName(joiningBot.getName());
        if (pendingDuel == null) {
            return;
        }

        if (!BotIdentityBridge.authenticate(pendingDuel, joiningBot)) {
            joiningBot.kickPlayer(ChatColor.RED + "Bot does not match an authenticated pending request.");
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
            Player owner = pendingPlayerUuid == null ? null : Bukkit.getPlayer(pendingPlayerUuid);

            if (owner == null || !owner.isOnline() || owner.equals(bot)) {
                if (pendingPlayerUuid != null) {
                    handler.abortPendingBotMatch(pendingPlayerUuid, null);
                }
                bot.kickPlayer(ChatColor.RED + "No pending bot match request found.");
                return;
            }

            if (!handler.isPendingDuel(pendingDuel)) {
                bot.kickPlayer(ChatColor.RED + "No pending bot match request found.");
                return;
            }

            PendingBotDuel consumedDuel = handler.consumePendingDuel(
                    owner.getUniqueId(), pendingDuel.getRequestToken());
            if (consumedDuel == null
                    || !consumedDuel.getRequestToken().equalsIgnoreCase(pendingDuel.getRequestToken())) {
                bot.kickPlayer(ChatColor.RED + "No pending bot match request found.");
                return;
            }

            PendingBotMatch pendingMatch = handler.acceptConnectedBot(bot, consumedDuel);
            if (pendingMatch == null) {
                handler.abortPendingBotMatch(owner.getUniqueId(),
                        ChatColor.RED + "Bot match setup became inconsistent. Please try again.");
                bot.kickPlayer(ChatColor.RED + "No pending bot match request found.");
                return;
            }

            handler.notifyBotRequestAccepted(bot, consumedDuel);

            owner.sendMessage(ChatColor.AQUA + bot.getName() + ChatColor.GRAY + " joined ("
                    + ChatColor.WHITE + pendingMatch.getConnectedBotCount() + ChatColor.GRAY + "/"
                    + ChatColor.WHITE + pendingMatch.getExpectedBotCount() + ChatColor.GRAY + ").");

            if (!pendingMatch.isComplete()) {
                handler.requestMissingBotsLater(pendingMatch);
                return;
            }

            // Give the final connection two ticks to finish its initial packet flush.
            Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(),
                    () -> startCompletedBotMatch(pendingMatch), 2L);
        }, 1L);
    }

    private void startCompletedBotMatch(PendingBotMatch pendingMatch) {
        Player owner = Bukkit.getPlayer(pendingMatch.getOwnerUuid());
        if (owner == null || !owner.isOnline()) {
            handler.abortPendingBotMatch(pendingMatch.getOwnerUuid(), null);
            return;
        }

        Match match = handler.startPendingBotMatch(pendingMatch);
        if (match == null) {
            return;
        }

        owner.sendMessage(ChatColor.AQUA + pendingMatch.getDisplayName() + ChatColor.WHITE + " started!");
        for (UUID startedBotUuid : pendingMatch.getConnectedBots()) {
            Player startedBot = Bukkit.getPlayer(startedBotUuid);
            PendingBotDuel botRequest = pendingMatch.getBotRequest(startedBotUuid);
            UUID targetUuid = handler.getBotTarget(startedBotUuid);
            if (startedBot != null && botRequest != null && targetUuid != null) {
                sendBotDuelStarted(owner, startedBot, botRequest, targetUuid,
                        handler.getBotFriendlyUuids(startedBotUuid));
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        handler.revokeAntiCheatBypass(player);
        BotIdentityBridge.release(player);

        if (handler.handlePendingBotDisconnect(uuid)) {
            return;
        }

        if (handler.isBotInMatch(uuid)) {
            // MatchGeneralListener handles the disconnect at MONITOR and may end the match.
            // Keep the bot metadata until then so MatchEndEvent can register the bot requeue.
            Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> handler.cleanupBotMatch(uuid));
            return;
        }

        if (handler.cancelPendingForParticipant(uuid,
                ChatColor.RED + "Bot match setup was cancelled because a participant disconnected.")) {
            return;
        }

        handler.consumePendingDuel(uuid);
    }

    @EventHandler
    public void onPartyMemberJoin(PartyMemberJoinEvent event) {
        handler.cancelPendingForParticipant(event.getMember().getUniqueId(),
                ChatColor.RED + "Bot match setup was cancelled because the player joined a party.");
        handler.cancelPendingForParticipant(event.getParty().getLeader(),
                ChatColor.RED + "Bot match setup was cancelled because the party changed.");
    }

    @EventHandler
    public void onPartyMemberLeave(PartyMemberLeaveEvent event) {
        handler.cancelPendingForParticipant(event.getMember().getUniqueId(),
                ChatColor.RED + "Bot match setup was cancelled because the party changed.");
    }

    @EventHandler
    public void onPartyMemberKick(PartyMemberKickEvent event) {
        handler.cancelPendingForParticipant(event.getMember().getUniqueId(),
                ChatColor.RED + "Bot match setup was cancelled because the party changed.");
    }

    @EventHandler
    public void onPartyDisband(PartyDisbandEvent event) {
        handler.cancelPendingForParticipant(event.getParty().getLeader(),
                ChatColor.RED + "Bot match setup was cancelled because the party was disbanded.");
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        Match match = event.getMatch();

        Set<UUID> botUuids = new HashSet<>();
        for (MatchTeam team : match.getTeams()) {
            for (UUID memberUuid : team.getAllMembers()) {
                if (handler.isBotInMatch(memberUuid)) {
                    botUuids.add(memberUuid);
                }
            }
        }

        if (botUuids.isEmpty()) {
            return;
        }

        for (UUID botUuid : botUuids) {
            if (handler.isBotRequeueAllowed(botUuid)) {
                registerBotRequeueData(botUuid);
                break;
            }
        }

        Set<UUID> humanOpponentUuids = new HashSet<>();
        for (UUID botUuid : botUuids) {
            for (UUID opponentUuid : handler.getBotOpponentUuids(botUuid)) {
                if (!botUuids.contains(opponentUuid)) {
                    humanOpponentUuids.add(opponentUuid);
                }
            }
        }

        String senderName = botUuids.size() == 1 ? getBotName(botUuids.iterator().next()) : "Bots";
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            for (UUID targetUuid : humanOpponentUuids) {
                sendBotGoodGame(targetUuid, senderName);
            }

            for (UUID botUuid : botUuids) {
                Player bot = Bukkit.getPlayer(botUuid);
                if (bot != null) {
                    sendBotDisconnect(bot);
                    bot.kickPlayer(ChatColor.GRAY + "Match ended. GG!");
                }
                handler.cleanupBotMatch(botUuid);
            }
        }, 20L);
    }

    private String getBotName(UUID botUuid) {
        Player bot = Bukkit.getPlayer(botUuid);
        return bot == null ? "Bot" : bot.getName();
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
                activeDuel.getLatencyMillis(), activeDuel.getMapRange(), activeDuel.getKbSelection(), activeDuel.getBuildUhcMode()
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
            if (gg.mineral.bot.identity.BotIdentityProtocol.REGISTER.equals(subChannel)) {
                if (identityBridge != null) identityBridge.receive(message);
            } else if (SUB_CHANNEL_BOT_DUEL_FAILED.equals(subChannel)) {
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

    private void sendBotDuelStarted(Player owner, Player bot, PendingBotDuel pendingDuel, UUID targetUuid,
            Set<UUID> friendlyUuids) {
        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDuelStarted");
            out.writeUTF(owner.getUniqueId().toString());
            out.writeUTF(bot.getUniqueId().toString());
            out.writeUTF(pendingDuel.getKitTypeId());
            out.writeUTF(pendingDuel.getDifficulty().getId());
            out.writeUTF(pendingDuel.getRequestToken());
            out.writeUTF(targetUuid.toString());
            out.writeInt(friendlyUuids.size());
            for (UUID friendlyUuid : friendlyUuids) {
                out.writeUTF(friendlyUuid.toString());
            }
            owner.sendPluginMessage(MicetPvP.getInstance(), CHANNEL, out.toByteArray());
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
