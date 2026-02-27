package eu.bcz.micetpvp.rematch.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.event.MatchEndEvent;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class RematchGeneralListener implements Listener {

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        MicetPvP.getInstance().getRematchHandler().registerRematches(event.getMatch());
    }

}