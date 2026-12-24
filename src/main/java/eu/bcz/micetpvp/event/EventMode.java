package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.event.PartyDisbandEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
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

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Pluggable behavior contract implemented by all 5 unified event modes:
 * Sumo, Brackets, LMS, Skywars, and Tournament.
 */
public interface EventMode {

    EventType getType();

    default int getMinPlayers(EventOptions options) {
        return Math.max(2, options.getTeamSize() * 2);
    }

    default int getMaxPlayers(EventSession session) {
        return -1;
    }

    default boolean canStart(EventSession session) {
        return session.getParticipants().size() >= getMinPlayers(session.getOptions());
    }

    default void onRecruitingStart(EventSession session) {
    }

    void onStart(EventSession session);

    default void onTick(EventSession session) {
    }

    default void onParticipantJoin(EventSession session, Player player) {
    }

    default void onParticipantLeave(EventSession session, UUID playerId, boolean disconnected) {
    }

    default void onSpectatorJoin(EventSession session, Player player) {
    }

    default void onSpectatorLeave(EventSession session, UUID playerId) {
    }

    /**
     * Called when an admin cancels the session.
     *
     * @return true if the mode deferred shutdown into CANCELLING state (e.g. Tournament option B),
     *         false if EventManager should end the session immediately.
     */
    default boolean onCancelRequested(EventSession session, CommandSender sender) {
        return false;
    }

    default void onEnd(EventSession session) {
    }

    default List<String> getScoreboardLines(EventSession session, Player viewer) {
        return Collections.emptyList();
    }

    default String getNameTagColor(EventSession session, Player target, Player viewer) {
        return "";
    }

    default boolean allowsSoupHealing(EventSession session, Player player) {
        return false;
    }

    default void onMove(EventSession session, PlayerMoveEvent event) {
    }

    default void onDamage(EventSession session, EntityDamageEvent event) {
    }

    default void onDamageByEntity(EventSession session, EntityDamageByEntityEvent event) {
    }

    default void onDeath(EventSession session, PlayerDeathEvent event) {
    }

    default void onFoodChange(EventSession session, FoodLevelChangeEvent event) {
    }

    default void onDropItem(EventSession session, PlayerDropItemEvent event) {
    }

    default void onPickupItem(EventSession session, PlayerPickupItemEvent event) {
    }

    default void onInventoryClick(EventSession session, InventoryClickEvent event) {
    }

    default void onInventoryOpen(EventSession session, InventoryOpenEvent event) {
    }

    default void onBlockBreak(EventSession session, BlockBreakEvent event) {
    }

    default void onBlockPlace(EventSession session, BlockPlaceEvent event) {
    }

    default void onPrepareCraft(EventSession session, PrepareItemCraftEvent event) {
    }

    default void onCraft(EventSession session, CraftItemEvent event) {
    }

    default void onInteractEntity(EventSession session, PlayerInteractEntityEvent event) {
    }

    default void onMatchTerminate(EventSession session, MatchTerminateEvent event) {
    }

    default void onPartyDisband(EventSession session, PartyDisbandEvent event) {
    }

    default void onPartyMemberRemoved(EventSession session, Party party, UUID memberId) {
    }
}
