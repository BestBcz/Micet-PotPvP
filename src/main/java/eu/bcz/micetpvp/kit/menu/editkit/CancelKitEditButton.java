package eu.bcz.micetpvp.kit.menu.editkit;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.kit.menu.kits.KitsMenu;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.util.InventoryUtils;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.List;

final class CancelKitEditButton extends Button {

    private final KitType kitType;

    CancelKitEditButton(KitType kitType) {
        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
    }

    @Override
    public String getName(Player player) {
        return ChatColor.RED.toString() + ChatColor.BOLD + MenuText.text(player, "ui.cancel");
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.YELLOW + MenuText.text(player, "ui.click-this-to-abort-editing-your-kit"),
            ChatColor.YELLOW + MenuText.text(player, "ui.and-return-to-the-kit-menu")
        );
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.WOOL;
    }

    @Override
    public byte getDamageValue(Player player) {
        return DyeColor.RED.getWoolData();
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        player.closeInventory();
        InventoryUtils.resetInventoryDelayed(player);

        new KitsMenu(kitType).openMenu(player);
    }

}