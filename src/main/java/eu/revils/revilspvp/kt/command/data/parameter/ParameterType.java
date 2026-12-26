package eu.revils.revilspvp.kt.command.data.parameter;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public interface ParameterType<T> {
    T transform(CommandSender sender, String source);

    default List<String> tabComplete(Player player, Set<String> flags, String source) {
        return Collections.emptyList();
    }
}
