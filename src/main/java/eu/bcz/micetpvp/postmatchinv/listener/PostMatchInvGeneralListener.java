package eu.bcz.micetpvp.postmatchinv.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import java.util.UUID;

public final class PostMatchInvGeneralListener implements Listener {
    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST)
    public void onMatchEnd(MatchEndEvent event) {
        // Elo is settled at NORMAL and announced at MONITOR; bot disconnects and rematch items are still deferred.
        MicetPvP.getInstance().getPostMatchInvHandler().recordMatch(event.getMatch());
    }

    @EventHandler
    public void onMatchCountdownStart(MatchCountdownStartEvent event) {
        for (MatchTeam team : event.getMatch().getTeams()) {
            for (UUID member : team.getAllMembers()) {
                MicetPvP.getInstance().getMatchHistoryService().cancelRequest(member);
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        MicetPvP.getInstance().getMatchHistoryService().cancelRequest(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        MicetPvP.getInstance().getMatchHistoryService().forgetViewer(event.getPlayer().getUniqueId());
    }
}
