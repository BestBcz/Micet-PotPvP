package eu.bcz.micetpvp.party;

import eu.bcz.micetpvp.MicetPvP;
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
    // HCF class assignment is intentionally disabled because this server does not run HCF.
    // public static final ItemStack ASSIGN_CLASSES = new ItemStack(Material.BLAZE_POWDER);
    public static final ItemStack START_TEAM_SPLIT_ITEM = new ItemStack(Material.DIAMOND_AXE);
    public static final ItemStack START_FFA_ITEM = new ItemStack(Material.GOLD_AXE);
    public static final ItemStack START_BOT_FIGHT_ITEM = new ItemStack(Material.IRON_AXE);
    public static final ItemStack OTHER_PARTIES_ITEM = new ItemStack(Material.SKULL_ITEM);

    static {
        ItemUtils.setDisplayName(LEAVE_PARTY_ITEM, RED + "Leave Party" + GRAY + " • " + RED + "离开队伍");
        ItemUtils.setDisplayName(START_TEAM_SPLIT_ITEM, AQUA + "Start Split Match" + GRAY + " • " + AQUA + "分队对战");
        ItemUtils.setDisplayName(START_FFA_ITEM, AQUA + "Start FFA Match" + GRAY + " • " + AQUA + "FFA对战");
        ItemUtils.setDisplayName(START_BOT_FIGHT_ITEM, AQUA + "Party Vs Bot" + GRAY + " • " + AQUA + "队伍人机对战");
        ItemUtils.setDisplayName(OTHER_PARTIES_ITEM, AQUA + "Other Parties" + GRAY + " • " + AQUA + "其他队伍");
    }

    public static ItemStack icon(Party party) {
        ItemStack item = new ItemStack(ICON_TYPE);

        String leaderName = MicetPvP.getInstance().getUuidCache().name(party.getLeader());
        String displayName = AQUA.toString() + BOLD + leaderName + WHITE + "'s Party" + GRAY + " • " + AQUA + "队伍信息";

        ItemUtils.setDisplayName(item, displayName);
        return item;
    }

}
