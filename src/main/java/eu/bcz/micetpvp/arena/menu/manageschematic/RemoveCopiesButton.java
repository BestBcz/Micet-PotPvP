package eu.bcz.micetpvp.arena.menu.manageschematic;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.List;
import java.util.logging.Level;

final class RemoveCopiesButton extends Button {

    private final ArenaSchematic schematic;

    RemoveCopiesButton(ArenaSchematic schematic) {
        this.schematic = Preconditions.checkNotNull(schematic, "schematic");
    }

    @Override
    public String getName(Player player) {
        return ChatColor.RED + MenuText.text(player, "ui.remove-copies-of") + schematic.getName() + "";
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.RED.toString() + ChatColor.BOLD + MenuText.text(player, "ui.click") + ChatColor.RED + MenuText.text(player, "ui.to-remove-1-copy"),
            ChatColor.RED.toString() + ChatColor.BOLD + MenuText.text(player, "ui.shift-click") + ChatColor.RED + MenuText.text(player, "ui.to-remove-10-copies"),
            "",
            ChatColor.AQUA + MenuText.text(player, "ui.scale-directly-to-a-desired-quantity"),
            ChatColor.AQUA + MenuText.text(player, "ui.with-arena-scale") + schematic.getName() + MenuText.text(player, "ui.count")
        );
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.REDSTONE_BLOCK;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        int existing = arenaHandler.countArenas(schematic);
        int remove = clickType.isShiftClick() ? 10 : 1;
        int desired = Math.max(existing - remove, 0);

        if (arenaHandler.getGrid().isBusy()) {
            player.sendMessage(ChatColor.RED + "Grid is busy.");
            return;
        }

        player.sendMessage(ChatColor.GREEN + "Starting...");

        arenaHandler.getGrid().scaleCopies(schematic, desired, () -> {
            player.sendMessage(ChatColor.GREEN + "Scaled " + schematic.getName() + " to " + desired + ".");
        }, throwable -> {
            MicetPvP.getInstance().getLogger().log(Level.SEVERE,
                    "Failed to remove copies of " + schematic.getName(), throwable);
            player.sendMessage(ChatColor.RED + "Failed to remove copies of " + schematic.getName() + ": " + throwable.getMessage());
        });
    }

}