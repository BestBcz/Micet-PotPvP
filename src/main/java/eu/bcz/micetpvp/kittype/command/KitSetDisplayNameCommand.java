package eu.bcz.micetpvp.kittype.command;

import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public class KitSetDisplayNameCommand {

	@Command(names = { "kittype setdisplayname" }, permission = "op", description = "Sets a kit-type's display name")
	public static void execute(Player player, @Param(name = "kittype") KitType kitType,
			@Param(name = "displayName", wildcard = true) String displayName) {
		kitType.setDisplayName(displayName);
		kitType.saveAsync();

		player.sendMessage(
				eu.bcz.micetpvp.MicetPvP.getInstance().getMessageConfig().get("admin.kittype.set-name.success"));
	}

}
