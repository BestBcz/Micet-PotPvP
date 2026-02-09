package eu.revils.revilspvp.queue;

import eu.revils.revilspvp.kt.util.ItemUtils;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import lombok.experimental.UtilityClass;
import static org.bukkit.ChatColor.*;

@UtilityClass
public final class QueueItems {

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

    static {
        ItemUtils.setDisplayName(JOIN_SOLO_UNRANKED_QUEUE_ITEM, AQUA + "Queue Unranked" + GRAY + " • " + AQUA + "匹配模式");
        ItemUtils.setDisplayName(LEAVE_SOLO_UNRANKED_QUEUE_ITEM, RED + "Leave Queue" + GRAY + " • " + AQUA + "离开匹配");

        ItemUtils.setDisplayName(JOIN_SOLO_RANKED_QUEUE_ITEM, AQUA + "Queue Ranked" + GRAY + " • " + AQUA + "排位模式");
        ItemUtils.setDisplayName(LEAVE_SOLO_RANKED_QUEUE_ITEM, RED + "Leave Ranked Queue" + GRAY + " • " + AQUA + "离开匹配");

       // ItemUtils.setDisplayName(JOIN_PARTY_UNRANKED_QUEUE_ITEM,
       //         GREEN + "Unranked 2v2 Matches" + GRAY + " (Right-Click)");
       // ItemUtils.setDisplayName(LEAVE_PARTY_UNRANKED_QUEUE_ITEM, RED + "Leave Party Queue" + GRAY + " (Right-Click)");

      //  ItemUtils.setDisplayName(JOIN_PARTY_RANKED_QUEUE_ITEM, AQUA + "Ranked 2v2 Matches" + GRAY + " (Right-Click)");
      //  ItemUtils.setDisplayName(LEAVE_PARTY_RANKED_QUEUE_ITEM, RED + "Leave Party Queue" + GRAY + " (Right-Click)");

        ItemUtils.setDisplayName(REQUEUE_ITEM, AQUA + "Play Again" + GRAY + " • " + AQUA + "再玩一局");
    }
}