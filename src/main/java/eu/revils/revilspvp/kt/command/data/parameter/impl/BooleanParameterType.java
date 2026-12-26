package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class BooleanParameterType implements ParameterType<Boolean> {
    private static final Map<String, Boolean> VALUES = new LinkedHashMap<>();

    static {
        VALUES.put("on", true);
        VALUES.put("yes", true);
        VALUES.put("false", false);
        VALUES.put("off", false);
        VALUES.put("no", false);
    }

    @Override
    public Boolean transform(CommandSender sender, String source) {
        Boolean value = VALUES.get(source.toLowerCase(Locale.ROOT));
        if (value == null) sender.sendMessage(ChatColor.RED + " " + source + " is not a valid boolean.");
        return value;
    }

    @Override
    public List<String> tabComplete(Player sender, Set<String> flags, String source) {
        return new ArrayList<>(VALUES.keySet());
    }
}
