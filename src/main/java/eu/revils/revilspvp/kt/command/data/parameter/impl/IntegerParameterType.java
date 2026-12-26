package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class IntegerParameterType implements ParameterType<Integer> {
    @Override
    public Integer transform(CommandSender sender, String source) {
        try {
            return Integer.parseInt(source);
        } catch (NumberFormatException e) {
            sender.sendMessage(ChatColor.RED + " " + source + " is not a valid number.");
            return null;
        }
    }
}
