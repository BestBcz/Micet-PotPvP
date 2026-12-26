package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class UUIDParameterType implements ParameterType<UUID> {
    @Override
    public UUID transform(CommandSender sender, String source) {
        if (sender instanceof Player && (source.isEmpty() || "self".equalsIgnoreCase(source))) {
            return ((Player) sender).getUniqueId();
        }
        try {
            return UUID.fromString(source);
        } catch (IllegalArgumentException e) {
            UUID cached = MicetPvP.getInstance().uuidCache.uuid(source);
            if (cached != null) return cached;
            Player player = Bukkit.getPlayer(source);
            if (player != null) return player.getUniqueId();
            sender.sendMessage(ChatColor.RED.toString() + source + " is not a valid UUID.");
            return null;
        }
    }

    @Override
    public List<String> tabComplete(Player sender, Set<String> flags, String source) {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (sender.canSee(player)) names.add(player.getName());
        }
        return names;
    }
}
