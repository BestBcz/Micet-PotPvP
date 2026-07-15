package eu.bcz.micetpvp.match.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class HubCommand {

    private static final long RATE_LIMIT_WINDOW_MILLIS = 60_000L;
    private static final int RATE_LIMIT_MAX_USES = 2;
    private static final Map<UUID, ArrayDeque<Long>> commandUses = new HashMap<>();
    private static long lastCleanupAt;

    @Command(names = { "hub", "lobby", "space", "ff" }, permission = "")
    public static void hub(Player sender) {
        if (!tryAcquireUse(sender.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "You can only use /hub twice per minute."
                    + ChatColor.GRAY + " • " + ChatColor.RED + "每分钟最多使用2次。");
            return;
        }

        MicetPvP plugin = MicetPvP.getInstance();
        MatchHandler matchHandler = plugin.getMatchHandler();
        Match playing = matchHandler.getMatchPlaying(sender);

        if (playing != null) {
            MatchState state = playing.getState();

            if (state == MatchState.COUNTDOWN || state == MatchState.IN_PROGRESS) {
                playing.messageAll(ChatColor.RED + sender.getName() + " forfeited and left the match."
                        + ChatColor.GRAY + " • " + ChatColor.RED + sender.getName() + " 已认输并离开比赛。");

                if (playing.forfeit(sender)) {
                    sender.sendMessage(ChatColor.RED + "You forfeited the match and returned to the lobby."
                            + ChatColor.GRAY + " • " + ChatColor.RED + "你已认输并返回大厅。");

                    if (!playing.returnPostMatchPlayerToLobby(sender)) {
                        plugin.getLobbyHandler().returnToLobby(sender);
                    }
                    return;
                }
            } else if (playing.returnPostMatchPlayerToLobby(sender)) {
                return;
            }
        }

        Match spectating = matchHandler.getMatchSpectating(sender);
        if (spectating != null) {
            if (!spectating.returnPostMatchPlayerToLobby(sender)) {
                spectating.removeSpectator(sender);
            }
            return;
        }

        plugin.getLobbyHandler().returnToLobby(sender);
    }

    private static synchronized boolean tryAcquireUse(UUID playerUuid) {
        long now = System.currentTimeMillis();

        if (now - lastCleanupAt >= RATE_LIMIT_WINDOW_MILLIS) {
            Iterator<Map.Entry<UUID, ArrayDeque<Long>>> iterator = commandUses.entrySet().iterator();
            while (iterator.hasNext()) {
                ArrayDeque<Long> uses = iterator.next().getValue();
                removeExpiredUses(uses, now);
                if (uses.isEmpty()) {
                    iterator.remove();
                }
            }
            lastCleanupAt = now;
        }

        ArrayDeque<Long> uses = commandUses.computeIfAbsent(playerUuid, ignored -> new ArrayDeque<>());
        removeExpiredUses(uses, now);

        if (uses.size() >= RATE_LIMIT_MAX_USES) {
            return false;
        }

        uses.addLast(now);
        return true;
    }

    private static void removeExpiredUses(ArrayDeque<Long> uses, long now) {
        while (!uses.isEmpty() && now - uses.peekFirst() >= RATE_LIMIT_WINDOW_MILLIS) {
            uses.removeFirst();
        }
    }
}
