package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.party.event.PartyDisbandEvent;
import eu.bcz.micetpvp.party.event.PartyMemberKickEvent;
import eu.bcz.micetpvp.party.event.PartyMemberLeaveEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;

/**
 * Single Bukkit listener that dispatches gameplay events to the owning EventSession's EventMode.
 * Prevents cross-mode interference (e.g. Sumo listeners firing inside Brackets).
 */
public final class EventModeDispatcherListener implements Listener {

    private final EventManager manager;

    public EventModeDispatcherListener(EventManager manager) {
        this.manager = manager;
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockY() == event.getTo().getBlockY()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }
        EventSession session = activeArenaSession(event.getPlayer());
        if (session != null) {
            session.getMode().onMove(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getEntity());
        if (session != null) {
            session.getMode().onDamage(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getEntity());
        if (session != null) {
            session.getMode().onDamageByEntity(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        EventSession session = activeArenaSession(event.getEntity());
        if (session != null) {
            session.getMode().onDeath(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFoodChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getEntity());
        if (session != null) {
            session.getMode().onFoodChange(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDropItem(PlayerDropItemEvent event) {
        EventSession session = activeArenaSession(event.getPlayer());
        if (session != null) {
            session.getMode().onDropItem(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickupItem(PlayerPickupItemEvent event) {
        EventSession session = activeArenaSession(event.getPlayer());
        if (session != null) {
            session.getMode().onPickupItem(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getWhoClicked());
        if (session != null) {
            session.getMode().onInventoryClick(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getPlayer());
        if (session != null) {
            session.getMode().onInventoryOpen(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        EventSession session = activeArenaSession(event.getPlayer());
        if (session != null) {
            session.getMode().onBlockBreak(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        EventSession session = activeArenaSession(event.getPlayer());
        if (session != null) {
            session.getMode().onBlockPlace(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (event.getViewers().isEmpty() || !(event.getViewers().get(0) instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getViewers().get(0));
        if (session != null) {
            session.getMode().onPrepareCraft(session, event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        EventSession session = activeArenaSession((Player) event.getWhoClicked());
        if (session != null) {
            session.getMode().onCraft(session, event);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        EventSession session = manager.getSession(event.getPlayer());
        if (session != null && session.getState() != EventState.ENDED) {
            session.getMode().onInteractEntity(session, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchTerminate(MatchTerminateEvent event) {
        EventSession tournament = manager.getTournamentForMatch(event.getMatch());
        if (tournament != null && tournament.getState() != EventState.ENDED) {
            tournament.getMode().onMatchTerminate(tournament, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPartyDisband(PartyDisbandEvent event) {
        for (EventSession session : manager.getAllActiveSessions()) {
            session.getMode().onPartyDisband(session, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPartyLeave(PartyMemberLeaveEvent event) {
        for (EventSession session : manager.getAllActiveSessions()) {
            session.getMode().onPartyMemberRemoved(session, event.getParty(), event.getMember().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPartyKick(PartyMemberKickEvent event) {
        for (EventSession session : manager.getAllActiveSessions()) {
            session.getMode().onPartyMemberRemoved(session, event.getParty(), event.getMember().getUniqueId());
        }
    }

    private EventSession activeArenaSession(Player player) {
        EventSession session = manager.getSession(player);
        return session != null && session.isOccupyingArena() ? session : null;
    }
}
