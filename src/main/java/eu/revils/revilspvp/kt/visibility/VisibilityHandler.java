package eu.revils.revilspvp.kt.visibility;

import org.bukkit.entity.Player;

@FunctionalInterface
public interface VisibilityHandler {
    VisibilityAction getAction(Player target, Player viewer);
}
