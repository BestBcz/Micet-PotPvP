package eu.bcz.micetpvp.kit.menu.editkit;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.collect.ImmutableList;

import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.List;

final class FillHealPotionsButton extends Button {

    private final short durability;

    FillHealPotionsButton(short durability) {
        this.durability = durability;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GOLD + MenuText.text(player, "ui.fill-empty-space");
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.YELLOW + MenuText.text(player, "ui.fill-your-empty-inventory-space"),
            ChatColor.YELLOW + MenuText.text(player, "ui.with-splash-health-potions")
        );
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.POTION;
    }

    // getDamageValue is for the data, not durability
    @Override
    public ItemStack getButtonItem(Player player) {
        ItemStack superItem = super.getButtonItem(player);

        superItem.setDurability(durability);

        return superItem;
    }

    @Override
    public void clicked(final Player player, int slot, ClickType clickType, InventoryView view) {
        ItemStack potion = new ItemStack(Material.POTION);

        potion.setDurability(durability);

        for (int i = 0; i < player.getInventory().getSize(); i++) {
            player.getInventory().addItem(potion);
        }
    }

}