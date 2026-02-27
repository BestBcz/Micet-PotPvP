package eu.bcz.micetpvp.Micet.command;

import eu.bcz.micetpvp.kit.menu.kits.KitsMenu;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.entity.Player;

public class EditKitCommand {

    @Command(names = { "editkits" }, permission = "")
    public static void editKits(Player player) {
        new SelectKitTypeMenu(kitType -> {
            new KitsMenu(kitType).openMenu(player);
        }, "Select a kit to edit...").openMenu(player);
    }

}
