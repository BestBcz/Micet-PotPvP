package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.bcz.micetpvp.util.InventoryUtils;
import org.bukkit.ChatColor;
import org.bukkit.GameMode; // 导入 GameMode
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;

public final class BuildCommand {

    @Command(names = { "build" }, permission = "op")
    public static void silent(Player sender) {
        if (sender.hasMetadata("Build")) {
            sender.removeMetadata("Build", MicetPvP.getInstance());
            sender.setGameMode(GameMode.SURVIVAL);
            sender.getInventory().clear();
            sender.getInventory().setArmorContents(null);
            InventoryUtils.resetInventoryNow(sender);
            sender.sendMessage(ChatColor.RED + "Build mode has been disabled.");
        } else {
            sender.setMetadata("Build", new FixedMetadataValue(MicetPvP.getInstance(), true));
            sender.setGameMode(GameMode.CREATIVE);
            sender.getInventory().clear();
            sender.getInventory().setArmorContents(null);
            sender.updateInventory();
            sender.sendMessage(ChatColor.GREEN + "Build mode has been enabled.");
        }
    }

}