package eu.bcz.micetpvp.postmatchinv.menu;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

final class PostMatchHealsLeftButton extends Button {

    private final String playerName;
    private final HealingMethod healingMethod;
    private final int healsRemaining;
    private final int missedHeals;

    PostMatchHealsLeftButton(String playerName, HealingMethod healingMethod, int healsRemaining, int missedHeals) {
        this.playerName = playerName;
        this.healingMethod = healingMethod;
        this.healsRemaining = healsRemaining;
        this.missedHeals = missedHeals;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GREEN.toString() + healsRemaining + " " + MenuText.text(player, "menu.heal-" + healingMethod.name().toLowerCase(java.util.Locale.ROOT) + (healsRemaining == 1 ? "-one" : "-many"));
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            ChatColor.YELLOW + MenuText.text(player, "menu.heals-left", playerName, healsRemaining, MenuText.text(player, "menu.heal-" + healingMethod.name().toLowerCase(java.util.Locale.ROOT) + (healsRemaining == 1 ? "-one" : "-many"))),
            ChatColor.YELLOW + MenuText.text(player, "menu.missed-heals", playerName, missedHeals)
        );
    }

    @Override
    public Material getMaterial(Player player) {
        return healingMethod.getIconType();
    }

    @Override
    public ItemStack getButtonItem(Player player) {
        ItemStack item = super.getButtonItem(player);
        item.setDurability(healingMethod.getIconDurability());
        return item;
    }

    @Override
    public int getAmount(Player player) {
        return Math.max(1, healsRemaining);
    }

}
