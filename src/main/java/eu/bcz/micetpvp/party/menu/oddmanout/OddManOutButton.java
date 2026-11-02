package eu.bcz.micetpvp.party.menu.oddmanout;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.util.Callback;

import org.bukkit.ChatColor;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.jetbrains.annotations.NotNull;

import java.util.List;

final class OddManOutButton extends Button {

    private final boolean oddManOut;
    private final Callback<Boolean> callback;

    OddManOutButton(boolean oddManOut, Callback<Boolean> callback) {
        this.oddManOut = oddManOut;
        this.callback = Preconditions.checkNotNull(callback, "callback");
    }

    @Override
    public String getName(Player player) {
        if (oddManOut) {
            return ChatColor.AQUA.toString() + ChatColor.BOLD + MenuText.text(player, "ui.add-a-bot-to-balance-teams");
        } else {
            return ChatColor.RED.toString() + ChatColor.BOLD + MenuText.text(player, "ui.continue-with-uneven-teams");
        }
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of();
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.WOOL;
    }

    @Override
    public byte getDamageValue(Player player) {
        return (oddManOut ? DyeColor.LIGHT_BLUE : DyeColor.RED).getWoolData();
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        callback.callback(oddManOut);
    }

}
