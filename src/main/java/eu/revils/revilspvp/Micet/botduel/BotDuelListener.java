package eu.revils.revilspvp.Micet.botduel;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchTeam;
import eu.revils.revilspvp.match.event.MatchEndEvent;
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

        // Check if this is a bot
        if (!handler.isBot(bot.getName())) {
            return;
        }

        // Bot names are "Bot_KITTYPE" (old) or "BOT_KITTYPESSS" (new)
        String name = bot.getName();
        String kitTypeId;

        if (name.startsWith("BOT_")) {
            // New format: BOT_{Kitname}{3位随机字母数字}
            // Length of prefix is 4, length of suffix is 3
            if (name.length() > 7) {
                kitTypeId = name.substring(4, name.length() - 3);
            } else {
                kitTypeId = name.substring(4); // Fallback
            }
        } else {
            // Old format: Bot_{Kitname}
            kitTypeId = name.substring(4);
        }

        // Schedule the match start for next tick to ensure bot is fully loaded
        Bukkit.getScheduler().runTaskLater(RevilsPvP.getInstance(), () -> {
            // Find a player who has a pending duel with this kit type
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.equals(bot))
                    continue;

                String pendingKit = handler.consumePendingDuel(player.getUniqueId());
                if (pendingKit != null && pendingKit.equalsIgnoreCase(kitTypeId)) {
                    // Found a matching pending duel request
                    boolean success = handler.startBotMatch(player, bot, kitTypeId);
                    if (success) {
                        player.sendMessage("§aBot duel started! Fight against " + bot.getName() + "!");
                        // Send start confirmation to Velocity
                        sendBotDuelStarted(player, bot, kitTypeId);
                    }
                    return;
                }
            }

            // No matching pending duel found, kick the bot
            bot.kickPlayer("§cNo pending duel request found.");
        }, 20L); // 1 second delay
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // If a bot quits, clean up
        if (handler.isBot(player.getName())) {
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
                    Bukkit.getScheduler().runTaskLater(RevilsPvP.getInstance(), () -> {
                        Player bot = Bukkit.getPlayer(memberUuid);
                        if (bot != null) {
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
            player.sendPluginMessage(RevilsPvP.getInstance(), "MineralBot", out.toByteArray());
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
                p.sendPluginMessage(RevilsPvP.getInstance(), "MineralBot", out.toByteArray());
                break;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
