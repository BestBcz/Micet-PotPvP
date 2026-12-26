package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class FloatParameterType implements ParameterType<Float> {
    @Override
    public Float transform(CommandSender sender, String source) {
        if (source.indexOf('e') < 0 && source.indexOf('E') < 0) {
            try {
                float number = Float.parseFloat(source);
                if (Float.isFinite(number)) return number;
            } catch (NumberFormatException ignored) {
                // Report invalid syntax and non-finite numbers identically.
            }
        }
        sender.sendMessage(ChatColor.RED.toString() + source + " is not a valid number.");
        return null;
    }
}
