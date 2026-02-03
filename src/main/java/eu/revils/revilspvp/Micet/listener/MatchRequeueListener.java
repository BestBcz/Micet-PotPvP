package eu.revils.revilspvp.Micet.listener;

import com.google.common.collect.Maps;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchState;
import eu.revils.revilspvp.match.event.MatchEndEvent;
import eu.revils.revilspvp.queue.QueueHandler;
import eu.revils.revilspvp.queue.QueueItems;
import eu.revils.revilspvp.util.ItemListener;
import eu.revils.revilspvp.validation.RevilsPvPValidation;
import lombok.Getter;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;

public class MatchRequeueListener extends ItemListener implements Listener {

    private static final Map<UUID, RequeueData> lastPlayedMap = Maps.newConcurrentMap();

    public MatchRequeueListener() {
        super(QueueItems.REQUEUE_ITEM);
    }

    @Override
    public void onRightClickInteraction(Player player, ItemStack item) {
        attemptRequeue(player);
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        Match match = event.getMatch();
        RequeueData data = new RequeueData(match.getKitType(), match.isRanked());

        for (UUID uuid : match.getAllPlayers()) {
            lastPlayedMap.put(uuid, data);
        }
    }

    private void attemptRequeue(Player player) {
        RequeueData data = lastPlayedMap.get(player.getUniqueId());

        if (data == null) {
            player.sendMessage(ChatColor.RED + "Could not find your last match data.");
            player.getInventory().remove(QueueItems.REQUEUE_ITEM);
            return;
        }

        if (!RevilsPvPValidation.canJoinQueue(player)) {
            return;
        }

        QueueHandler queueHandler = RevilsPvP.getInstance().getQueueHandler();
        boolean success = queueHandler.joinQueue(player, data.kitType, data.ranked);

        if (success) {
            player.getInventory().remove(QueueItems.REQUEUE_ITEM);
            player.updateInventory();
            // queueHandler handles the success message
        }
    }

    public static boolean hasRequeueData(UUID uuid) {
        return lastPlayedMap.containsKey(uuid);
    }

    private static class RequeueData {
        private final KitType kitType;
        private final boolean ranked;

        public RequeueData(KitType kitType, boolean ranked) {
            this.kitType = kitType;
            this.ranked = ranked;
        }
    }

}
