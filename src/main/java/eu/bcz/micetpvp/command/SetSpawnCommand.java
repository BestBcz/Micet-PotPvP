package eu.bcz.micetpvp.command;

import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * /setspawn command, updates spawn location
 * (spawn location is used when teleporting players to the lobby)
 *
 * {@link org.bukkit.World#setSpawnLocation(int, int, int, float, float)}
 * stores the full spawn orientation in MicetSpigot world data.
 */
public final class SetSpawnCommand {

    @Command(names = { "setspawn" }, permission = "op")
    public static void setSpawn(Player sender) {
        Location loc = sender.getLocation();

        sender.getWorld().setSpawnLocation(
                loc.getBlockX(),
                loc.getBlockY(),
                loc.getBlockZ(),
                loc.getYaw(),
                loc.getPitch());

        sender.sendMessage(
                eu.bcz.micetpvp.MicetPvP.getInstance().getMessageConfig().get("admin.setspawn.success"));
    }

}