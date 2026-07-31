package eu.bcz.micetpvp.match;

import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

/**
 * Applies the stable blue/red team colors shared by the fight modes.
 */
public final class TeamKitColorUtils {

    private TeamKitColorUtils() {
    }

    public static void applyWoolColor(Match match, Player player) {
        applyColors(match, player, false);
    }

    public static void applyWoolAndLeatherColors(Match match, Player player) {
        applyColors(match, player, true);
    }

    private static void applyColors(Match match, Player player, boolean colorLeather) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        if (team == null || match.getTeams().isEmpty()) {
            return;
        }

        boolean blue = match.getTeams().get(0) == team;
        byte woolData = (blue ? DyeColor.BLUE : DyeColor.RED).getWoolData();
        Color leatherColor = blue ? Color.BLUE : Color.RED;

        if (colorLeather) {
            ItemStack[] armor = player.getInventory().getArmorContents();
            for (ItemStack item : armor) {
                colorItem(item, woolData, leatherColor, true);
            }
            player.getInventory().setArmorContents(armor);
        }

        ItemStack[] contents = player.getInventory().getContents();
        for (ItemStack item : contents) {
            colorItem(item, woolData, leatherColor, colorLeather);
        }
        player.getInventory().setContents(contents);
        player.updateInventory();
    }

    private static void colorItem(ItemStack item, byte woolData, Color leatherColor, boolean colorLeather) {
        if (item == null) {
            return;
        }

        if (item.getType() == Material.WOOL) {
            item.setDurability(woolData);
        }

        if (!colorLeather) {
            return;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta instanceof LeatherArmorMeta) {
            LeatherArmorMeta leatherMeta = (LeatherArmorMeta) meta;
            leatherMeta.setColor(leatherColor);
            item.setItemMeta(leatherMeta);
        }
    }
}
