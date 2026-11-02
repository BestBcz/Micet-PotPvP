package eu.bcz.micetpvp.arena.menu.manageschematics;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.command.ManageCommand;
import eu.bcz.micetpvp.util.menu.MenuBackButton;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

public final class ManageSchematicsMenu extends Menu {

    public ManageSchematicsMenu() {
        super();
        setAutoUpdate(true);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        Map<Integer, Button> buttons = new HashMap<>();
        int index = 0;

        buttons.put(index++, new MenuBackButton(p -> new ManageCommand.ManageMenu().openMenu(p)));

        for (ArenaSchematic schematic : arenaHandler.getSchematics()) {
            buttons.put(index++, new ManageSchematicButton(schematic));
        }

        return buttons;
    }

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "ui.manage-schematics");
    }

}