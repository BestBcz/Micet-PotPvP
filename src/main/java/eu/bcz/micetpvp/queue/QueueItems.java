package eu.bcz.micetpvp.queue;

import eu.bcz.micetpvp.rematch.RematchItems;
import eu.bcz.micetpvp.match.PostMatchItems;
import eu.revils.revilspvp.kt.util.ItemUtils;
import lombok.experimental.UtilityClass;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import static org.bukkit.ChatColor.AQUA;
import static org.bukkit.ChatColor.GRAY;
import static org.bukkit.ChatColor.RED;

@UtilityClass
public final class QueueItems {

    public static final int DEFAULT_SOLO_LEAVE_QUEUE_SLOT = 4;

    public static final ItemStack JOIN_SOLO_UNRANKED_QUEUE_ITEM = new ItemStack(Material.IRON_SWORD);
    public static final ItemStack LEAVE_SOLO_UNRANKED_QUEUE_ITEM = new ItemStack(Material.INK_SACK, 1,
            (byte) DyeColor.RED.getDyeData());

    public static final ItemStack JOIN_SOLO_RANKED_QUEUE_ITEM = new ItemStack(Material.DIAMOND_SWORD);
    public static final ItemStack LEAVE_SOLO_RANKED_QUEUE_ITEM = new ItemStack(Material.INK_SACK, 1,
            (byte) DyeColor.RED.getDyeData());

    public static final ItemStack JOIN_PARTY_UNRANKED_QUEUE_ITEM = new ItemStack(Material.IRON_SWORD);
    public static final ItemStack LEAVE_PARTY_UNRANKED_QUEUE_ITEM = new ItemStack(Material.INK_SACK, 1,
            (byte) DyeColor.RED.getDyeData());

    public static final ItemStack JOIN_PARTY_RANKED_QUEUE_ITEM = new ItemStack(Material.DIAMOND_SWORD);
    public static final ItemStack LEAVE_PARTY_RANKED_QUEUE_ITEM = new ItemStack(Material.INK_SACK, 1,
            (byte) DyeColor.RED.getDyeData());

    public static final ItemStack REQUEUE_ITEM = new ItemStack(Material.PAPER);
    public static final ItemStack QUEUE_INVITE_ITEM = new ItemStack(Material.PAPER);

    static {
        ItemUtils.setDisplayName(JOIN_SOLO_UNRANKED_QUEUE_ITEM,
                AQUA + "Queue Unranked" + GRAY + " \u2022 " + AQUA + "\u5339\u914d\u6a21\u5f0f");
        ItemUtils.setDisplayName(LEAVE_SOLO_UNRANKED_QUEUE_ITEM,
                RED + "Leave Queue" + GRAY + " \u2022 " + RED + "\u79bb\u5f00\u5339\u914d");

        ItemUtils.setDisplayName(JOIN_SOLO_RANKED_QUEUE_ITEM,
                AQUA + "Queue Ranked" + GRAY + " \u2022 " + AQUA + "\u6392\u4f4d\u6a21\u5f0f");
        ItemUtils.setDisplayName(LEAVE_SOLO_RANKED_QUEUE_ITEM,
                RED + "Leave Ranked Queue" + GRAY + " \u2022 " + RED + "\u79bb\u5f00\u5339\u914d");

        ItemUtils.setDisplayName(REQUEUE_ITEM,
                AQUA + "Play Again" + GRAY + " \u2022 " + AQUA + "\u518d\u73a9\u4e00\u5c40");
        ItemUtils.setDisplayName(QUEUE_INVITE_ITEM,
                AQUA + "Send Invite" + GRAY + " \u2022 " + AQUA + "\u53d1\u9001\u9080\u8bf7");
    }

    public static int normalizeHotbarSlot(int slot) {
        return slot >= 0 && slot < 9 ? slot : DEFAULT_SOLO_LEAVE_QUEUE_SLOT;
    }

    public static void clearPostMatchActionItems(Player player) {
        clearPostMatchActionItems(player, true);
    }

    public static void clearPostMatchRequeueItems(Player player) {
        clearPostMatchActionItems(player, false);
    }

    private static void clearPostMatchActionItems(Player player, boolean includeRematchItems) {
        PlayerInventory inventory = player.getInventory();

        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);

            if (stack == null) {
                continue;
            }

            if (stack.isSimilar(REQUEUE_ITEM)
                    || (includeRematchItems && isRematchItem(stack))) {
                inventory.setItem(i, null);
            }
        }
    }

    public static void applyPostMatchSoloQueueItems(Player player, boolean ranked) {
        applyPostMatchSoloQueueItems(player, ranked, DEFAULT_SOLO_LEAVE_QUEUE_SLOT);
    }

    public static void applyPostMatchSoloQueueItems(Player player, boolean ranked, int leaveQueueSlot) {
        applyPostMatchSoloQueueItems(player, ranked, leaveQueueSlot, true);
    }

    public static void applyPostMatchSoloQueueItemsKeepingRematch(Player player, boolean ranked, int leaveQueueSlot) {
        applyPostMatchSoloQueueItems(player, ranked, leaveQueueSlot, false);
    }

    /**
     * Checks whether an item is one of the action buttons used while a player is
     * waiting for a finished match to terminate.
     */
    public static boolean isPostMatchActionItem(ItemStack stack) {
        return stack != null && (stack.isSimilar(REQUEUE_ITEM)
                || stack.isSimilar(LEAVE_SOLO_UNRANKED_QUEUE_ITEM)
                || stack.isSimilar(LEAVE_SOLO_RANKED_QUEUE_ITEM)
                || stack.isSimilar(PostMatchItems.RETURN_TO_LOBBY_ITEM)
                || isRematchItem(stack));
    }

    private static void applyPostMatchSoloQueueItems(Player player, boolean ranked, int leaveQueueSlot, boolean includeRematchItems) {
        PlayerInventory inventory = player.getInventory();
        boolean keepReturnToLobbyItem = PostMatchItems.hasReturnToLobbyItem(player);
        leaveQueueSlot = normalizeHotbarSlot(leaveQueueSlot);

        if (keepReturnToLobbyItem && leaveQueueSlot == PostMatchItems.RETURN_TO_LOBBY_SLOT) {
            leaveQueueSlot = DEFAULT_SOLO_LEAVE_QUEUE_SLOT;
        }

        clearPostMatchActionItems(player, includeRematchItems);

        if (leaveQueueSlot != 0) {
            inventory.setItem(0, QUEUE_INVITE_ITEM.clone());
        }

        inventory.setItem(leaveQueueSlot, (ranked ? LEAVE_SOLO_RANKED_QUEUE_ITEM : LEAVE_SOLO_UNRANKED_QUEUE_ITEM).clone());

        if (keepReturnToLobbyItem) {
            PostMatchItems.applyReturnToLobbyItemInDefaultSlot(player);
        }

        inventory.setHeldItemSlot(leaveQueueSlot);
        player.updateInventory();
    }

    private static boolean isRematchItem(ItemStack stack) {
        return stack.isSimilar(RematchItems.REQUEST_REMATCH_ITEM)
                || stack.isSimilar(RematchItems.SENT_REMATCH_ITEM)
                || stack.isSimilar(RematchItems.ACCEPT_REMATCH_ITEM);
    }
}
