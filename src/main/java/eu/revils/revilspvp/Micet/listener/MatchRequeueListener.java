package eu.revils.revilspvp.Micet.listener;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.lobby.LobbyHandler;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.match.MatchState;
import eu.revils.revilspvp.match.MatchTeam;
import eu.revils.revilspvp.queue.QueueHandler;
import eu.revils.revilspvp.queue.QueueItems;
import eu.revils.revilspvp.util.ItemListener;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import eu.revils.revilspvp.kittype.KitType;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MatchRequeueListener extends ItemListener {

    private static final Map<UUID, RequeueData> requeueDataMap = new ConcurrentHashMap<>();

    public MatchRequeueListener() {
        addHandler(QueueItems.REQUEUE_ITEM, this::handleRequeue);
    }

    public static boolean hasRequeueData(UUID uuid) {
        return requeueDataMap.containsKey(uuid);
    }

    public static void pushData(UUID uuid, KitType kitType, boolean ranked) {
        requeueDataMap.put(uuid, new RequeueData(kitType, ranked));
    }

    @Getter
    @RequiredArgsConstructor
    public static class RequeueData {
        private final KitType kitType;
        private final boolean ranked;
    }

    private void handleRequeue(Player player) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(player);

        if (match == null) {
            // Check if player just finished a match (handled by LobbyHandler, but good for
            // safety)
            attemptRequeueFromLobby(player);
            return;
        }

        if (match.getState() != MatchState.ENDING && match.getState() != MatchState.TERMINATED) {
            player.sendMessage(ChatColor.RED + "You can only queue for a new match when this one ends.");
            return;
        }

        // Logic for requeueing
        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null) { // Spectator
            if (attemptRequeueFromLobby(player))
                return;
            return;
        }

        // Use the previous match data to requeue
        // Since we are in the match, we can just use the kit type and queue
        QueueHandler queueHandler = RevilsPvP.getInstance().getQueueHandler();
        boolean ranked = match.isRanked();

        // Check if player is already in a queue
        if (queueHandler.isQueued(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You are already in a queue.");
            return;
        }

        if (ranked) {
            queueHandler.joinQueue(player, match.getKitType(), true);
        } else {
            queueHandler.joinQueue(player, match.getKitType(), false);
        }
    }

    private boolean attemptRequeueFromLobby(Player player) {
        if (hasRequeueData(player.getUniqueId())) {
            RequeueData data = requeueDataMap.get(player.getUniqueId());
            QueueHandler queueHandler = RevilsPvP.getInstance().getQueueHandler();

            if (queueHandler.isQueued(player.getUniqueId())) {
                player.sendMessage(ChatColor.RED + "You are already in a queue.");
                return true;
            }

            if (data.isRanked()) {
                queueHandler.joinQueue(player, data.getKitType(), true);
            } else {
                queueHandler.joinQueue(player, data.getKitType(), false);
            }

            // Optionally remove data after use?
            // requeueDataMap.remove(player.getUniqueId()); // Keep it for now so they can
            // spam it if they want?
            // Usually we might want to keep it until they join a new match or quit.
            return true;
        }
        return false;
    }
}
