package eu.bcz.micetpvp.kittype.command;

import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class KitTypeBetaCommand {

    @Command(names = { "kittype beta" }, permission = "op", description = "Toggles whether a kit-type displays a BETA badge in menus")
    public static void execute(Player player, @Param(name = "kitname") KitType kitType) {
        boolean enabled = !kitType.isBeta();
        kitType.setBeta(enabled);
        kitType.saveAsync();

        player.sendMessage(ChatColor.YELLOW + "KitType " + kitType.getColoredDisplayName() + ChatColor.YELLOW
                + (enabled ? " is now marked as" + KitType.BETA_MENU_SUFFIX : " is no longer marked as BETA")
                + ChatColor.YELLOW + " in menus.");
    }
}
