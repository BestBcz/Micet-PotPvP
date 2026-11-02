package eu.bcz.micetpvp.match;

import eu.revils.revilspvp.kt.util.ItemUtils;
import lombok.experimental.UtilityClass;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.rematch.RematchItems;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import static org.bukkit.ChatColor.GRAY;
import static org.bukkit.ChatColor.RED;

@UtilityClass
public final class PostMatchItems {

    public static final int RETURN_TO_LOBBY_SLOT = 8;

    public static int resolveRequeueSlot(Player player) {
        return MicetPvP.getInstance().getSettingHandler().getSetting(player, Setting.REQUEUE_IN_HELD_SLOT)
                ? QueueItems.normalizeHotbarSlot(player.getInventory().getHeldItemSlot()) : 2;
    }

    /** Initial buttons for the legacy path, including bot matches. Called after the respawn delay. */
    public static void applyInitialRequeueItems(Player player, boolean allowRematches) {
        int requeueSlot = resolveRequeueSlot(player);
        player.getInventory().setItem(requeueSlot, QueueItems.REQUEUE_ITEM.clone());
        if (allowRematches) {
            int rematchSlot = requeueSlot == 2 ? 3 : 2;
            player.getInventory().setItem(rematchSlot, RematchItems.REQUEST_REMATCH_ITEM.clone());
            applyReturnToLobbyItem(player, requeueSlot, rematchSlot);
        } else {
            applyReturnToLobbyItem(player, requeueSlot);
        }
        player.updateInventory();
    }
    public static final ItemStack RETURN_TO_LOBBY_ITEM = new ItemStack(
            Material.INK_SACK, 1, DyeColor.WHITE.getDyeData());

    static {
        ItemUtils.setDisplayName(RETURN_TO_LOBBY_ITEM,
                RED + "Return to Lobby" + GRAY + " • " + RED + "返回大厅");
    }

    public static boolean hasReturnToLobbyItem(Player player) {
        PlayerInventory inventory = player.getInventory();

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && stack.isSimilar(RETURN_TO_LOBBY_ITEM)) {
                return true;
            }
        }

        return false;
    }

    public static void clearReturnToLobbyItem(Player player) {
        PlayerInventory inventory = player.getInventory();

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && stack.isSimilar(RETURN_TO_LOBBY_ITEM)) {
                inventory.setItem(slot, null);
            }
        }
    }

    public static void applyReturnToLobbyItem(Player player, int... reservedSlots) {
        clearReturnToLobbyItem(player);

        int targetSlot = findAvailableSlot(reservedSlots);
        player.getInventory().setItem(targetSlot, RETURN_TO_LOBBY_ITEM.clone());
    }

    public static void applyReturnToLobbyItemInDefaultSlot(Player player) {
        clearReturnToLobbyItem(player);
        player.getInventory().setItem(RETURN_TO_LOBBY_SLOT, RETURN_TO_LOBBY_ITEM.clone());
    }

    private static int findAvailableSlot(int... reservedSlots) {
        if (!isReserved(RETURN_TO_LOBBY_SLOT, reservedSlots)) {
            return RETURN_TO_LOBBY_SLOT;
        }

        for (int slot = RETURN_TO_LOBBY_SLOT - 1; slot >= 0; slot--) {
            if (!isReserved(slot, reservedSlots)) {
                return slot;
            }
        }

        return RETURN_TO_LOBBY_SLOT;
    }

    private static boolean isReserved(int slot, int... reservedSlots) {
        if (reservedSlots == null) {
            return false;
        }

        for (int reservedSlot : reservedSlots) {
            if (slot == reservedSlot) {
                return true;
            }
        }

        return false;
    }
}
