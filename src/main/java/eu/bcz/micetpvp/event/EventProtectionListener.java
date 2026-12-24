package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Registered protection & lifecycle listener for all active Event sessions.
 * Replaces the previously unregistered Morpheus GameListeners.
 */
public final class EventProtectionListener implements Listener {

    private final EventManager manager;

    public EventProtectionListener(EventManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        EventSession session = manager.getSession(player);
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(player.getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                Location target = session.isSpectator(player.getUniqueId())
                        ? session.resolveSpectatorLocation()
                        : session.resolveEventLobbyLocation();
                if (target != null) {
                    player.teleport(target);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            Player damager = (Player) event.getDamager();
            EventSession session = manager.getSession(damager);
            if (session != null && session.isOccupyingArena()
                    && (session.isSpectator(damager.getUniqueId()) || isProtectedLobbyPhase(session))) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockBreak(BlockBreakEvent event) {
        EventSession session = manager.getSession(event.getPlayer());
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(event.getPlayer().getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockPlace(BlockPlaceEvent event) {
        EventSession session = manager.getSession(event.getPlayer());
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(event.getPlayer().getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDropItem(PlayerDropItemEvent event) {
        EventSession session = manager.getSession(event.getPlayer());
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPickupItem(PlayerPickupItemEvent event) {
        EventSession session = manager.getSession(event.getPlayer());
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(event.getPlayer().getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (Menu.getCurrentlyOpenedMenus().containsKey(player.getName())) {
            return;
        }
        EventSession session = manager.getSession(player);
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(player.getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (Menu.getCurrentlyOpenedMenus().containsKey(player.getName())) {
            return;
        }
        EventSession session = manager.getSession(player);
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(player.getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        EventSession session = manager.getSession(player);
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (session.isSpectator(player.getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setFoodLevel(20);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        EventSession session = manager.getSession(player);
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        if (EventSession.isLeaveItem(event.getItem())
                && event.getAction().name().contains("RIGHT_")) {
            event.setCancelled(true);
            String name = EventMenuText.name(player, session.getType());
            session.removePlayer(player.getUniqueId(), false, true);
            MenuText.send(player, "event.player-left", name);
            return;
        }
        if (session.isSpectator(player.getUniqueId()) || isProtectedLobbyPhase(session)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEnderPearlTeleport(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL) {
            return;
        }
        EventSession session = manager.getSession(event.getPlayer());
        if (session != null && session.isOccupyingArena()
                && (session.isSpectator(event.getPlayer().getUniqueId()) || isProtectedLobbyPhase(session))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        manager.handleHostQuitFromQueue(player.getUniqueId());
        EventSession session = manager.getSession(player);
        if (session != null) {
            session.removePlayer(player.getUniqueId(), true, false);
        }
    }

    private static boolean isProtectedLobbyPhase(EventSession session) {
        EventState state = session.getState();
        return state == EventState.RECRUITING || state == EventState.PAIRING;
    }
}
