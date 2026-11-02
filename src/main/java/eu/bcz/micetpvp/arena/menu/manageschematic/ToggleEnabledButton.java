package eu.bcz.micetpvp.arena.menu.manageschematic;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.menu.Button;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.io.IOException;
import java.util.List;

final class ToggleEnabledButton extends Button {

    private final ArenaSchematic schematic;

    ToggleEnabledButton(ArenaSchematic schematic) {
        this.schematic = Preconditions.checkNotNull(schematic, "schematic");
    }

    @Override
    public String getName(Player player) {
        if (schematic.isEnabled()) {
            return ChatColor.RED + MenuText.text(player, "ui.disable") + schematic.getName();
        } else {
            return ChatColor.GREEN + MenuText.text(player, "ui.enable") + schematic.getName();
        }
    }

    @Override
    public List<String> getDescription(Player player) {
        if (schematic.isEnabled()) {
            return ImmutableList.of(
                "",
                ChatColor.YELLOW + MenuText.text(player, "ui.click-to-disable") + schematic.getName() + MenuText.text(player, "ui.which-will-prevent-matches"),
                ChatColor.YELLOW + MenuText.text(player, "ui.being-scheduled-on-these-arenas-admin"),
                ChatColor.YELLOW + MenuText.text(player, "ui.commands-will-not-be-impacted")
            );
        } else {
            return ImmutableList.of(
                    "",
                    ChatColor.YELLOW + MenuText.text(player, "ui.click-to-enable") + schematic.getName() + MenuText.text(player, "ui.which-will-allow-matches"),
                    ChatColor.YELLOW + MenuText.text(player, "ui.to-be-scheduled-on-these-arenas")
            );
        }
    }

    @Override
    public Material getMaterial(Player player) {
        // we invert our normal logic here to show the 'potential' state (similiar to
        // video player play/pause buttons)
        return schematic.isEnabled() ? Material.REDSTONE_BLOCK : Material.EMERALD_BLOCK;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        schematic.setEnabled(!schematic.isEnabled());

        try {
            MicetPvP.getInstance().getArenaHandler().saveSchematics();
        } catch (IOException ex) {
            player.sendMessage(ChatColor.RED + "Failed to save " + schematic.getName() + ": " + ex.getMessage());
            ex.printStackTrace();
        }
    }

}