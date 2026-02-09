package eu.revils.revilspvp.kittype.command;

import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class KitTypeBotDuelCommand {

    @Command(names = { "kittype botduel" }, permission = "op", description = "Toggles whether a kit-type can be used for bot duels")
    public static void execute(Player player, @Param(name = "kitname") KitType kitType) {
        boolean enabled = !kitType.isBotDuelEnabled();
        kitType.setBotDuelEnabled(enabled);
        kitType.saveAsync();

        player.sendMessage(ChatColor.YELLOW + "KitType " + kitType.getColoredDisplayName() + ChatColor.YELLOW
                + (enabled ? " is now enabled" : " is now disabled") + " for bot duel.");
    }
}
