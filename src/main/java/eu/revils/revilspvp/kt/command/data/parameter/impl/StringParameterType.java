package eu.revils.revilspvp.kt.command.data.parameter.impl;

import eu.revils.revilspvp.kt.command.data.parameter.ParameterType;
import org.bukkit.command.CommandSender;

public final class StringParameterType implements ParameterType<String> {
    @Override
    public String transform(CommandSender sender, String source) {
        return source;
    }
}
