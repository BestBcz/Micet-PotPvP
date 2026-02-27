package eu.bcz.micetpvp.kittype.command;

import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class KitSaveDefaultCommand {

    @Command(names = "kit saveDefault", permission = "op")
    public static void kitSaveDefault(Player sender, @Param(name = "kit type") KitType kitType) {
        kitType.setDefaultArmor(sender.getInventory().getArmorContents());
        kitType.setDefaultInventory(sender.getInventory().getContents());
        kitType.saveAsync();

        eu.bcz.micetpvp.MicetPvP.getInstance().getMessageConfig().get("admin.kittype.save.success")
                .replace("<kit>", kitType.toString());
        sender.sendMessage(eu.bcz.micetpvp.MicetPvP.getInstance().getMessageConfig()
                .get("admin.kittype.save.success").replace("<kit>", kitType.toString()));
    }

}