package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class BotDuelListener implements Listener {

    private final BotDuelHandler handler = BotDuelHandler.getInstance();

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotJoin(PlayerJoinEvent event) {
        Player bot = event.getPlayer();

        PendingBotDuel pendingDuel = handler.matchPendingDuelByBotName(bot.getName());
        if (pendingDuel == null) {
            return;
        }

        handler.grantAntiCheatBypass(bot);

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            UUID pendingPlayerUuid = pendingDuel.getPlayerUuid();
            Player player = pendingPlayerUuid == null ? null : Bukkit.getPlayer(pendingPlayerUuid);

            if (player == null || !player.isOnline() || player.equals(bot)) {
                if (pendingPlayerUuid != null) {
                    handler.consumePendingDuel(pendingPlayerUuid);
                }
                bot.kickPlayer(ChatColor.RED + "No pending duel request found.");
                return;
            }

            PendingBotDuel consumedDuel = handler.consumePendingDuel(player.getUniqueId());
            if (consumedDuel == null
                    || !consumedDuel.getRequestToken().equalsIgnoreCase(pendingDuel.getRequestToken())) {
                bot.kickPlayer(ChatColor.RED + "No pending duel request found.");
                return;
            }

            boolean success = handler.startBotMatch(player, bot, consumedDuel.getKitTypeId());
            if (success) {
                player.sendMessage(ChatColor.GREEN + "Bot duel started! Fight against " + bot.getName() + "!");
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
                    Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
                        Player bot = Bukkit.getPlayer(memberUuid);
                        if (bot != null) {
                            bot.chat("Match ended. GG!");
                            sendBotDisconnect(bot);
                            bot.kickPlayer(ChatColor.YELLOW + "Match ended. GG!");
                        }
                        handler.cleanupBotMatch(memberUuid);
                    }, 100L);
                }
            }
        }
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
            player.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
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
                player.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
                break;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
