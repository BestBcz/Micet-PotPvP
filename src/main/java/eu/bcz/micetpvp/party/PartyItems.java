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
    public static final ItemStack PARTY_MATCHES_ITEM = new ItemStack(Material.DIAMOND_AXE);
    public static final ItemStack PARTY_EVENTS_ITEM = new ItemStack(Material.DIAMOND_PICKAXE);
    public static final ItemStack OTHER_PARTIES_ITEM = new ItemStack(Material.SKULL_ITEM);

    static {
        ItemUtils.setDisplayName(LEAVE_PARTY_ITEM, RED + "Leave Party" + GRAY + " • " + RED + "离开队伍");
        ItemUtils.setDisplayName(PARTY_MATCHES_ITEM, AQUA + "Party Matches" + GRAY + " • " + AQUA + "队伍对战");
        ItemUtils.setDisplayName(PARTY_EVENTS_ITEM, AQUA + "Party Events" + GRAY + " • " + AQUA + "队内活动");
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
