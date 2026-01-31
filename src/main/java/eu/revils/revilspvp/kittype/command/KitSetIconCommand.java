package eu.revils.revilspvp.kittype.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public class KitSetIconCommand {

	@Command(names = { "kittype seticon" }, permission = "op", description = "Sets a kit-type's icon")
	public static void execute(Player player, @Param(name = "kittype") KitType kitType) {
		if (player.getItemInHand() == null) {
			player.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.kittype.icon.no-item"));
			return;
		}

		kitType.setIcon(player.getItemInHand().getData());
		kitType.saveAsync();

		player.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.kittype.icon.success"));
	}

}
