package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class CaveUhcEntityRepairListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCountdown(MatchCountdownStartEvent event) {
        Match match = event.getMatch();
        // VisibilityUtils restores the countdown flicker at tick 10; let the tracker settle.
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (match.getState() == MatchState.COUNTDOWN || match.getState() == MatchState.IN_PROGRESS) {
                EntitySyncUtils.repairMatchModernViewers(match);
            }
        }, 12L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchStart(MatchStartEvent event) {
        Match match = event.getMatch();

        repair(match);

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (match.getState() == MatchState.IN_PROGRESS) {
                repair(match);
            }
        }, 2L);
    }

    private void repair(Match match) {
        // Preserve the older CAVEUHC repair for 1.7; all modes now repair 1.8 starts.
        if ("CAVEUHC".equalsIgnoreCase(match.getKitType().getId())) EntitySyncUtils.repairMatchLegacyParticipants(match);
        EntitySyncUtils.repairMatchModernViewers(match);
    }
}
