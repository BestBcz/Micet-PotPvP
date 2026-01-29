package eu.revils.revilspvp.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.util.InventoryUtils;
import org.bukkit.ChatColor;
import org.bukkit.GameMode; // 导入 GameMode
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;

public final class BuildCommand {

    @Command(names = { "build" }, permission = "op")
    public static void silent(Player sender) {
        if (sender.hasMetadata("Build")) {
            sender.removeMetadata("Build", RevilsPvP.getInstance());
            sender.setGameMode(GameMode.SURVIVAL);
            sender.getInventory().clear();
            sender.getInventory().setArmorContents(null);
            InventoryUtils.resetInventoryNow(sender);
            sender.sendMessage(ChatColor.RED + "Build mode has been disabled.");
        } else {
            // on
            sender.setMetadata("Build", new FixedMetadataValue(RevilsPvP.getInstance(), true));
            sender.setGameMode(GameMode.CREATIVE);
            sender.getInventory().clear();
            sender.getInventory().setArmorContents(null);
            sender.updateInventory();
            sender.sendMessage(ChatColor.GREEN + "Build mode has been enabled.");
        }
    }

}