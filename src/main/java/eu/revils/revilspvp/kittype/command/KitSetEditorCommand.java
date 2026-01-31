package eu.revils.revilspvp.kittype.command;

import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public class KitSetEditorCommand {

    @Command(names = { "kittype seteditor" }, permission = "op", description = "Sets a kit-type's editor items")
    public static void execute(Player player, @Param(name = "kittype") KitType kitType) {
        kitType.setEditorItems(player.getInventory().getContents());
        kitType.saveAsync();

        player.sendMessage(
                eu.revils.revilspvp.RevilsPvP.getInstance().getMessageConfig().get("admin.kittype.set-editor.success"));
    }

}
