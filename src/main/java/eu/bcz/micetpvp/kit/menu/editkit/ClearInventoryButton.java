package eu.bcz.micetpvp.kit.menu.editkit;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.List;

final class ClearInventoryButton extends Button {

    @Override
    public String getName(Player player) {
        return ChatColor.YELLOW.toString() + ChatColor.BOLD + MenuText.text(player, "ui.clear-inventory");
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.YELLOW + MenuText.text(player, "ui.this-will-clear-your-inventory"),
            ChatColor.YELLOW + MenuText.text(player, "ui.so-you-can-start-over")
        );
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.WOOL;
    }

    @Override
    public byte getDamageValue(Player player) {
        return DyeColor.YELLOW.getWoolData();
    }

    @Override
    public void clicked(final Player player, int slot, ClickType clickType, InventoryView view) {
        player.getInventory().clear();

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);
    }

}