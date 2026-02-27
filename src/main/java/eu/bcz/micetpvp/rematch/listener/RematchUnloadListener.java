package eu.bcz.micetpvp.rematch.listener;

import eu.bcz.micetpvp.MicetPvP;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class RematchUnloadListener implements Listener {

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        MicetPvP.getInstance().getRematchHandler().unloadRematchData(event.getPlayer());
    }

}