package eu.revils.revilspvp.lobby;

import eu.revils.revilspvp.kt.util.ItemUtils;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import lombok.experimental.UtilityClass;

import static eu.revils.revilspvp.RevilsPvPLang.LEFT_ARROW;
import static eu.revils.revilspvp.RevilsPvPLang.RIGHT_ARROW;
import static org.bukkit.ChatColor.*;

import org.bukkit.ChatColor;

@UtilityClass
public final class LobbyItems {

    public static final ItemStack SPECTATE_RANDOM_ITEM = new ItemStack(Material.COMPASS);
    public static final ItemStack SPECTATE_MENU_ITEM = new ItemStack(Material.PAPER);
    public static final ItemStack ENABLE_SPEC_MODE_ITEM = new ItemStack(Material.REDSTONE_TORCH_ON);
    public static final ItemStack DISABLE_SPEC_MODE_ITEM = new ItemStack(Material.LEVER);
    public static final ItemStack MANAGE_ITEM = new ItemStack(Material.NAME_TAG);
    public static final ItemStack PLAYER_SETTINGS = new ItemStack(Material.REDSTONE_COMPARATOR);
    public static final ItemStack UNFOLLOW_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.RED.getDyeData());
    public static final ItemStack PLAYER_STATISTICS = new ItemStack(Material.SKULL_ITEM, 1, (byte) 3);
    public static final ItemStack MICET_MENU = new ItemStack(Material.COMPASS);
    public static final ItemStack MICET_SETTINGS = new ItemStack(Material.BOOK);
    public static final ItemStack VIEW_INVENTORY_ITEM = new ItemStack(Material.BOOK);


    static {
        ItemUtils.setDisplayName(SPECTATE_RANDOM_ITEM, AQUA + "Random Spectate" + GRAY + " • " + AQUA + "随机观战");
        ItemUtils.setDisplayName(SPECTATE_MENU_ITEM, AQUA + "Spectate Menu" + GRAY + " • " + AQUA +  " 观战菜单");
        ItemUtils.setDisplayName(ENABLE_SPEC_MODE_ITEM, AQUA + "Enable Spectator Mode" + GRAY + " • " + AQUA + "观战模式");
        ItemUtils.setDisplayName(DISABLE_SPEC_MODE_ITEM, RED + "Disable Spectator Mode" + GRAY + " • " + AQUA + "退出观战模式");
        ItemUtils.setDisplayName(MANAGE_ITEM, AQUA + "Create Party" + GRAY + " • " + AQUA + "创建队伍");
        ItemUtils.setDisplayName(PLAYER_SETTINGS, AQUA + "Settings" + GRAY + " • " + AQUA + "设置");
        ItemUtils.setDisplayName(UNFOLLOW_ITEM, RED + "Stop Following" + GRAY + " • " + AQUA + "停止跟随");
        ItemUtils.setDisplayName(PLAYER_STATISTICS, DARK_GREEN + "Leaderboards" + GRAY + " • " + AQUA + " 排行榜");
        ItemUtils.setDisplayName(MICET_MENU, AQUA + "Micet" + WHITE + " Menu");
        ItemUtils.setDisplayName(MICET_SETTINGS, AQUA + "Settings" + GRAY + " • " + AQUA + "设置");

    }

}