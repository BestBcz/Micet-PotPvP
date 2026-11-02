package eu.bcz.micetpvp.arena.menu.manageschematics;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.arena.menu.manageschematic.ManageSchematicMenu;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.List;

final class ManageSchematicButton extends Button {

    private final ArenaSchematic schematic;

    ManageSchematicButton(ArenaSchematic schematic) {
        this.schematic = Preconditions.checkNotNull(schematic, "schematic");
    }

    @Override
    public String getName(Player player) {
        return ChatColor.YELLOW + MenuText.text(player, "ui.manage") + schematic.getName();
    }

    @Override
    public List<String> getDescription(Player player) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        int totalCopies = 0;
        int inUseCopies = 0;

        for (Arena arena : arenaHandler.getArenas(schematic)) {
            totalCopies++;

            if (arena.isInUse()) {
                inUseCopies++;
            }
        }

        List<String> description = new ArrayList<>();

        description.add("");
        description.add(ChatColor.GREEN + MenuText.text(player, "ui.enabled") + ChatColor.WHITE + (schematic.isEnabled() ? MenuText.text(player, "ui.yes") : MenuText.text(player, "ui.no")));
        description.add(ChatColor.GREEN + MenuText.text(player, "ui.copies") + ChatColor.WHITE + totalCopies);
        description.add(ChatColor.GREEN + MenuText.text(player, "ui.copies-in-use") + ChatColor.WHITE + inUseCopies);

        return description;
    }

    @Override
    public int getAmount(Player player) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        return arenaHandler.getArenas(schematic).size();
    }

    @Override
    public Material getMaterial(Player player) {
        return schematic.isEnabled() ? Material.EMERALD_BLOCK : Material.REDSTONE_BLOCK;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        player.closeInventory();
        new ManageSchematicMenu(schematic).openMenu(player);
    }

}