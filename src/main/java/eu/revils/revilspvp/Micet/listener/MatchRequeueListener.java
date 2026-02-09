package eu.revils.revilspvp.Micet.listener;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.lobby.LobbyHandler;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.match.MatchState;
import eu.revils.revilspvp.match.MatchTeam;
import eu.revils.revilspvp.queue.QueueHandler;
import eu.revils.revilspvp.queue.QueueItems;
import eu.revils.revilspvp.rematch.RematchItems;
import eu.revils.revilspvp.util.InventoryUtils;
import eu.revils.revilspvp.util.ItemListener;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import eu.revils.revilspvp.kittype.KitType;
import lombok.Getter;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MatchRequeueListener extends ItemListener {

    private static final int REQUEUE_TIMEOUT_SECONDS = 30;
    private static final Map<UUID, RequeueData> requeueDataMap = new ConcurrentHashMap<>();
    private static boolean cleanupTaskStarted = false;

    public MatchRequeueListener() {
        addHandler(QueueItems.REQUEUE_ITEM, this::handleRequeue);
        
        // Start the cleanup task only once
        startCleanupTask();
    }
    
    private static synchronized void startCleanupTask() {
        if (cleanupTaskStarted) {
            return;
        }
        cleanupTaskStarted = true;
        
        // Remove expired requeue entries
        Bukkit.getScheduler().runTaskTimer(RevilsPvP.getInstance(), () -> {
            Iterator<Map.Entry<UUID, RequeueData>> iterator = requeueDataMap.entrySet().iterator();

            while (iterator.hasNext()) {
                Map.Entry<UUID, RequeueData> entry = iterator.next();
                RequeueData requeueData = entry.getValue();

                if (requeueData.isExpired()) {
                    Player player = Bukkit.getPlayer(entry.getKey());

                    if (player != null && player.isOnline()) {
                        // Reset inventory to remove the expired requeue item
                        InventoryUtils.resetInventoryDelayed(player);
                    }

                    iterator.remove();
                }
            }
        }, 20L, 20L);
    }

    public static boolean hasRequeueData(UUID uuid) {
        RequeueData data = requeueDataMap.get(uuid);
        return data != null && !data.isExpired();
    }

    public static void pushData(UUID uuid, KitType kitType, boolean ranked) {
        requeueDataMap.put(uuid, new RequeueData(kitType, ranked, REQUEUE_TIMEOUT_SECONDS));
    }
    
    public static void removeData(UUID uuid) {
        requeueDataMap.remove(uuid);
    }

    @Getter
    public static class RequeueData {
        private final KitType kitType;
        private final boolean ranked;
        private final Instant expiresAt;
        
        public RequeueData(KitType kitType, boolean ranked, int durationSeconds) {
            this.kitType = kitType;
            this.ranked = ranked;
            this.expiresAt = Instant.now().plusSeconds(durationSeconds);
        }
        
        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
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
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        if (team == null) { // Pure spectator (not a player who died)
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

            // Before teleporting back to lobby from an ending match, convert the
            // post-match requeue item into leave-queue state immediately.
            removePostMatchItemsAndShowLeaveQueue(player);

            // Optionally remove data after use?
            // requeueDataMap.remove(player.getUniqueId()); // Keep it for now so they can
            // spam it if they want?
            // Usually we might want to keep it until they join a new match or quit.
            return true;
        }
        return false;
    }

    private void removePostMatchItemsAndShowLeaveQueue(Player player) {
        ItemStack inHand = player.getItemInHand();
        if (inHand != null && inHand.isSimilar(QueueItems.REQUEUE_ITEM)) {
            player.setItemInHand(QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM.clone());
        }

        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack == null) {
                continue;
            }

            if (stack.isSimilar(QueueItems.REQUEUE_ITEM) ||
                    stack.isSimilar(RematchItems.REQUEST_REMATCH_ITEM) ||
                    stack.isSimilar(RematchItems.SENT_REMATCH_ITEM) ||
                    stack.isSimilar(RematchItems.ACCEPT_REMATCH_ITEM)) {
                player.getInventory().setItem(i, null);
            }
        }

        player.getInventory().setItem(4, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM.clone());
        player.updateInventory();
    }
}
