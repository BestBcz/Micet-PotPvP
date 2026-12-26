package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class WorldParameterType implements ParameterType<World> {
    @Override
    public World transform(CommandSender sender, String source) {
        World world = Bukkit.getWorld(source);
        if (world == null) sender.sendMessage(ChatColor.RED + "No world with the name " + source + " found.");
        return world;
    }

    @Override
    public List<String> tabComplete(Player sender, Set<String> flags, String source) {
        return Bukkit.getWorlds().stream().map(World::getName).collect(Collectors.toList());
    }
}
