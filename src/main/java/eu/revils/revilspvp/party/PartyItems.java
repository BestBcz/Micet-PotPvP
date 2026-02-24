package eu.revils.revilspvp.party;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kt.util.ItemUtils;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import lombok.experimental.UtilityClass;

import static org.bukkit.ChatColor.*;

@UtilityClass
public final class PartyItems {

    public static final Material ICON_TYPE = Material.NETHER_STAR;

    public static final ItemStack LEAVE_PARTY_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.RED.getDyeData());
    public static final ItemStack ASSIGN_CLASSES = new ItemStack(Material.BLAZE_POWDER);
    public static final ItemStack START_TEAM_SPLIT_ITEM = new ItemStack(Material.DIAMOND_AXE);
    public static final ItemStack START_FFA_ITEM = new ItemStack(Material.GOLD_AXE);
    public static final ItemStack OTHER_PARTIES_ITEM = new ItemStack(Material.SKULL_ITEM);

    static {
        ItemUtils.setDisplayName(LEAVE_PARTY_ITEM, RED + "Leave Party" + GRAY + " • " + RED + "离开队伍");
        ItemUtils.setDisplayName(ASSIGN_CLASSES, GREEN + "HCF Kits" + GRAY + " • " + GREEN + "HCF套件");
        ItemUtils.setDisplayName(START_TEAM_SPLIT_ITEM, AQUA + "Start Split Match" + GRAY + " • " + AQUA + "分队对战");
        ItemUtils.setDisplayName(START_FFA_ITEM, YELLOW + "Start FFA Match" + GRAY + " • " + YELLOW + "FFA对战");
        ItemUtils.setDisplayName(OTHER_PARTIES_ITEM, LIGHT_PURPLE + "Other Parties" + GRAY + " • " + LIGHT_PURPLE + "其他队伍");
    }

    public static ItemStack icon(Party party) {
        ItemStack item = new ItemStack(ICON_TYPE);

        String leaderName = RevilsPvP.getInstance().getUuidCache().name(party.getLeader());
        String displayName = YELLOW.toString() + BOLD + leaderName + YELLOW + "'s Party" + GRAY + " • " + YELLOW + "队伍信息";

        ItemUtils.setDisplayName(item, displayName);
        return item;
    }

}
