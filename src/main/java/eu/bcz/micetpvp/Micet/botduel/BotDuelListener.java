package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

/**
 * Listener for bot duel related events.
 * Handles:
 * - Bot joining and starting match
 * - Match ending and bot disconnection
 */
public class BotDuelListener implements Listener {

    private final BotDuelHandler handler = BotDuelHandler.getInstance();

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBotJoin(PlayerJoinEvent event) {
        Player bot = event.getPlayer();

        String kitTypeId = handler.matchPendingKitTypeByBotName(bot.getName());

        // Check if this is a bot
        if (kitTypeId == null) {
            return;
        }

        handler.grantAntiCheatBypass(bot);

        // Schedule the match start for next tick to ensure bot is fully loaded
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            UUID pendingPlayerUuid = handler.findPendingPlayerByKitType(kitTypeId);
            if (pendingPlayerUuid == null) {
                bot.kickPlayer("§cNo pending duel request found.");
                return;
            }

            Player player = Bukkit.getPlayer(pendingPlayerUuid);
            if (player == null || !player.isOnline() || player.equals(bot)) {
                handler.consumePendingDuel(pendingPlayerUuid);
                bot.kickPlayer("§cNo pending duel request found.");
                return;
            }

            String pendingKit = handler.consumePendingDuel(player.getUniqueId());
            if (pendingKit == null || !pendingKit.equalsIgnoreCase(kitTypeId)) {
                bot.kickPlayer("§cNo pending duel request found.");
                return;
            }

            boolean success = handler.startBotMatch(player, bot, kitTypeId);
            if (success) {
                player.sendMessage("§aBot duel started! Fight against " + bot.getName() + "!");
                // Send start confirmation to Velocity
                sendBotDuelStarted(player, bot, kitTypeId);
            } else {
                bot.kickPlayer("§cFailed to start bot duel.");
            }
        }, 20L); // 1 second delay
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        handler.revokeAntiCheatBypass(player);

        // If a bot quits, clean up
        if (handler.isBotInMatch(uuid)) {
            handler.cleanupBotMatch(uuid);
            return;
        }

        // If a player quits who had a pending duel, clean up
        handler.consumePendingDuel(uuid);
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        Match match = event.getMatch();

        // Check if any bots were in this match
        for (MatchTeam team : match.getTeams()) {
            for (UUID memberUuid : team.getAllMembers()) {
                if (handler.isBotInMatch(memberUuid)) {
                    // Schedule bot kick after a delay
                    Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
                        Player bot = Bukkit.getPlayer(memberUuid);
                        if (bot != null) {
                            bot.chat("Match ended. GG!");
                            // Send disconnect request to Velocity
                            sendBotDisconnect(bot);
                            // Kick from server
                            bot.kickPlayer("§eMatch ended. GG!");
                        }
                        handler.cleanupBotMatch(memberUuid);
                    }, 100L); // 5 second delay to show results
                }
            }
        }
    }

    /**
     * Send a plugin message to Velocity indicating bot duel has started.
     */
    private void sendBotDuelStarted(Player player, Player bot, String kitType) {
        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDuelStarted");
            out.writeUTF(player.getUniqueId().toString());
            out.writeUTF(bot.getUniqueId().toString());
            out.writeUTF(kitType);
            player.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Send a plugin message to Velocity requesting bot disconnection.
     */
    private void sendBotDisconnect(Player bot) {
        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDisconnect");
            out.writeUTF(bot.getUniqueId().toString());
            // Send via any online player (could be the bot itself or another player)
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
                break;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
