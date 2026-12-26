package eu.revils.revilspvp.kt.visibility;

import org.bukkit.entity.Player;

@FunctionalInterface
public interface OverrideHandler {
    OverrideAction getAction(Player target, Player viewer);
}
