package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang.StringUtils;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class GameModeParameterType implements ParameterType<GameMode> {
    @Override
    public GameMode transform(CommandSender sender, String source) {
        if (source.equals("-0*toggle*0-") && sender instanceof Player) {
            return ((Player) sender).getGameMode() == GameMode.CREATIVE ? GameMode.SURVIVAL : GameMode.CREATIVE;
        }
        for (GameMode mode : GameMode.values()) {
            if (StringUtils.startsWithIgnoreCase(mode.name(), source) || String.valueOf(mode.getValue()).equals(source)) {
                return mode;
            }
        }
        sender.sendMessage(ChatColor.RED + "No gamemode with the name " + source + " found.");
        return null;
    }

    @Override
    public List<String> tabComplete(Player sender, Set<String> flags, String source) {
        List<String> names = new ArrayList<>();
        for (GameMode mode : GameMode.values()) {
            if (StringUtils.startsWithIgnoreCase(mode.name(), source)) names.add(mode.name());
        }
        return names;
    }
}
