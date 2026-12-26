package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class PlayerParameterType implements ParameterType<Player> {
    @Override
    public Player transform(CommandSender sender, String source) {
        if (sender instanceof Player && (source.isEmpty() || "self".equalsIgnoreCase(source))) {
            return (Player) sender;
        }
        Player player = Bukkit.getServer().getPlayer(source);
        if (player == null) sender.sendMessage(ChatColor.RED + "No player with the name " + source + " found.");
        return player;
    }

    @Override
    public List<String> tabComplete(Player sender, Set<String> flags, String source) {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }
}
