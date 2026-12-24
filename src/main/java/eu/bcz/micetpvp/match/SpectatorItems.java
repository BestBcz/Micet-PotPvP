package eu.bcz.micetpvp.match;

import eu.revils.revilspvp.kt.util.ItemUtils;
import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import lombok.experimental.UtilityClass;

import static org.bukkit.ChatColor.*;

@UtilityClass
public final class SpectatorItems {

    public static final ItemStack SHOW_SPECTATORS_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.GRAY.getDyeData());
    public static final ItemStack HIDE_SPECTATORS_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.LIME.getDyeData());

    public static final ItemStack VIEW_INVENTORY_ITEM = new ItemStack(Material.BOOK);

    // these items both do the same thing but we change the name if
    // clicking the item will reuslt in the player being removed
    // from their party. both serve the function of returning a player
    // to the lobby.
    // https://github.com/FrozenOrb/MicetPvP-SI/issues/37
    public static final ItemStack RETURN_TO_LOBBY_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.RED.getDyeData());
    public static final ItemStack LEAVE_PARTY_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.RED.getDyeData());
    public static final ItemStack TOURNAMENT_NEXT_MATCH_ITEM = new ItemStack(Material.EYE_OF_ENDER);
    public static final ItemStack TOURNAMENT_MATCH_MENU_ITEM = new ItemStack(Material.COMPASS);

    static {
        ItemUtils.setDisplayName(SHOW_SPECTATORS_ITEM, GRAY + "Show Spectators" + GRAY + " • " + GRAY + "显示观察者");
        ItemUtils.setDisplayName(HIDE_SPECTATORS_ITEM, WHITE + "Hide Spectators" + GRAY + " • " + WHITE + "隐藏观察者");

        ItemUtils.setDisplayName(VIEW_INVENTORY_ITEM, AQUA + "View Inventory" + GRAY + " • " + AQUA + "查看物品栏");

        ItemUtils.setDisplayName(RETURN_TO_LOBBY_ITEM, RED + "Return Lobby" + GRAY + " • " + RED + "回到大厅");
        ItemUtils.setDisplayName(LEAVE_PARTY_ITEM, RED + "Leave Party" + GRAY + " • " + RED + "离开队伍");
        ItemUtils.setDisplayName(TOURNAMENT_NEXT_MATCH_ITEM, AQUA + "Next Match" + GRAY + " • " + AQUA + "随机切换对局");
        ItemUtils.setDisplayName(TOURNAMENT_MATCH_MENU_ITEM, YELLOW + "Switch Match" + GRAY + " • " + YELLOW + "切换锦标赛对局");
    }

}