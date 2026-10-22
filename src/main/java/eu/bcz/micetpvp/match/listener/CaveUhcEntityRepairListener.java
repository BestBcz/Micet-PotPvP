package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class CaveUhcEntityRepairListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchStart(MatchStartEvent event) {
        Match match = event.getMatch();

        if (!"CAVEUHC".equalsIgnoreCase(match.getKitType().getId())) {
            return;
        }

        EntitySyncUtils.repairMatchParticipants(match);

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (match.getState() == MatchState.IN_PROGRESS) {
                EntitySyncUtils.repairMatchParticipants(match);
            }
        }, 2L);
    }

}
