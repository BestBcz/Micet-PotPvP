package eu.bcz.micetpvp.kit.menu.kits;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.kit.KitHandler;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.List;

final class KitDeleteButton extends Button {

    private final KitType kitType;
    private final int slot;

    KitDeleteButton(KitType kitType, int slot) {
        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.slot = slot;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.RED.toString() + ChatColor.BOLD + MenuText.text(player, "ui.delete");
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.RED + MenuText.text(player, "ui.click-here-to-delete-this-kit"),
            ChatColor.RED + MenuText.text(player, "ui.you-will") + ChatColor.BOLD + MenuText.text(player, "ui.not") + ChatColor.RED + MenuText.text(player, "ui.be-able-to"),
            ChatColor.RED + MenuText.text(player, "ui.recover-this-kit")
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
        KitHandler kitHandler = MicetPvP.getInstance().getKitHandler();
        kitHandler.removeKit(player, kitType, this.slot);
    }

}