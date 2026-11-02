package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/** Read-only copies refreshed from the current online player, scoped to one match. */
public final class FancyPlayerInventory {
    private static final Map<UUID, View> views = new HashMap<>();
    private static BukkitTask refreshTask;

    private FancyPlayerInventory() {}

    public static void initialize(MicetPvP plugin) {
        shutdown();
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (View view : new ArrayList<>(views.values())) view.refresh();
        }, 2L, 2L);
    }

    public static boolean canView(Player viewer, Player target, Match match) {
        if (viewer == null || target == null || match == null || !viewer.isOnline() || !target.isOnline()
                || match.getState() != MatchState.IN_PROGRESS) return false;
        MatchHandler handler = MicetPvP.getInstance().getMatchHandler();
        return handler.getMatchSpectating(viewer) == match && match.isSpectator(viewer.getUniqueId())
                && handler.getMatchPlaying(target) == match && match.getTeam(target.getUniqueId()) != null
                && !handler.isSpectatingMatch(target);
    }

    public static boolean open(Player target, Player viewer) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchSpectating(viewer);
        if (!canView(viewer, target, match)) return false;
        View previous = views.get(viewer.getUniqueId());
        if (previous != null) previous.close();
        View view = new View(match, target, viewer);
        view.copyFrom(target);
        // Closing the old inventory must not unregister the newly created view.
        viewer.openInventory(view.inventory);
        if (viewer.getOpenInventory().getTopInventory() != view.inventory) return false;
        views.put(view.viewerId, view);
        return true;
    }

    public static boolean isViewing(Player player) { return views.containsKey(player.getUniqueId()); }

    public static boolean isView(Inventory inventory) { return inventory.getHolder() instanceof View; }

    public static void closed(Player player, Inventory inventory) {
        View view = views.get(player.getUniqueId());
        if (view != null && view.inventory == inventory) views.remove(view.viewerId);
    }

    public static void closeRelated(Player player) {
        for (View view : new ArrayList<>(views.values())) {
            if (view.viewerId.equals(player.getUniqueId()) || view.targetId.equals(player.getUniqueId())) view.close();
        }
    }

    public static void closeMatch(Match match) {
        for (View view : new ArrayList<>(views.values())) if (view.match == match) view.close();
    }

    public static void shutdown() {
        if (refreshTask != null) refreshTask.cancel();
        refreshTask = null;
        for (View view : new ArrayList<>(views.values())) view.close();
        views.clear();
    }

    /** Armor first, main inventory in the middle, hotbar last. Never shares item references. */
    public static ItemStack[] layout(ItemStack[] contents, ItemStack[] armor) {
        ItemStack[] result = new ItemStack[45];
        for (int i = 0; i < 4; i++) result[i] = armor[3 - i];
        System.arraycopy(contents, 9, result, 9, 27);
        System.arraycopy(contents, 0, result, 36, 9);
        return PostMatchPlayer.copyItems(result);
    }

    private static final class View implements InventoryHolder {
        private final Match match;
        private final UUID targetId;
        private final UUID viewerId;
        private final Inventory inventory;

        private View(Match match, Player target, Player viewer) {
            this.match = match;
            targetId = target.getUniqueId();
            viewerId = viewer.getUniqueId();
            inventory = Bukkit.createInventory(this, 45, MenuText.text(viewer, "menu.live-inventory-title", target.getName()));
        }

        @Override public Inventory getInventory() { return inventory; }

        private void refresh() {
            Player viewer = Bukkit.getPlayer(viewerId);
            Player target = Bukkit.getPlayer(targetId);
            if (!canView(viewer, target, match) || viewer.getOpenInventory().getTopInventory() != inventory) {
                close();
                return;
            }
            copyFrom(target);
        }

        private void copyFrom(Player target) {
            ItemStack[] current = layout(target.getInventory().getContents(), target.getInventory().getArmorContents());
            for (int slot = 0; slot < current.length; slot++) {
                if (!Objects.equals(inventory.getItem(slot), current[slot])) inventory.setItem(slot, current[slot]);
            }
        }

        private void close() {
            views.remove(viewerId, this);
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null && viewer.getOpenInventory().getTopInventory() == inventory) viewer.closeInventory();
        }
    }
}