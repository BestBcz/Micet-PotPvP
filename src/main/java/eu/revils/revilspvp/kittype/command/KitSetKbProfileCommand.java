package eu.revils.revilspvp.kittype.command;

import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public class KitSetKbProfileCommand {

    @Command(names = { "kittype setkbprofile" }, permission = "op", description = "Sets a kit-type's knockback profile")
    public static void execute(Player player, @Param(name = "kittype") KitType kitType,
            @Param(name = "knockbackProfile", wildcard = true) String knockbackProfile) {
        kitType.setKnockbackProfile(knockbackProfile);
        kitType.saveAsync();

        player.sendMessage(ChatColor.YELLOW + "Updated knockback profile for " + kitType.getDisplayName() + " to "
                + ChatColor.LIGHT_PURPLE + knockbackProfile + ChatColor.YELLOW + ".");
    }

}
