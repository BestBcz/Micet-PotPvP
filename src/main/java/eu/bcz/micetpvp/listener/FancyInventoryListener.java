package eu.bcz.micetpvp.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.match.event.MatchSpectatorLeaveEvent;
import eu.bcz.micetpvp.util.FancyPlayerInventory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class FancyInventoryListener implements Listener {
    public FancyInventoryListener() { FancyPlayerInventory.initialize(MicetPvP.getInstance()); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (FancyPlayerInventory.isView(event.getView().getTopInventory())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (FancyPlayerInventory.isView(event.getView().getTopInventory())) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        FancyPlayerInventory.closed((Player) event.getPlayer(), event.getInventory());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) { FancyPlayerInventory.closeRelated(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) { FancyPlayerInventory.closeRelated(event.getEntity()); }

    @EventHandler
    public void onLeave(MatchSpectatorLeaveEvent event) { FancyPlayerInventory.closeRelated(event.getSpectator()); }

    @EventHandler
    public void onEnd(MatchEndEvent event) { FancyPlayerInventory.closeMatch(event.getMatch()); }

    @EventHandler
    public void onTerminate(MatchTerminateEvent event) { FancyPlayerInventory.closeMatch(event.getMatch()); }
}