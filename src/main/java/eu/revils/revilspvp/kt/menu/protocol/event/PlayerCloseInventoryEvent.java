package eu.revils.revilspvp.kt.menu.protocol.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

public final class PlayerCloseInventoryEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public PlayerCloseInventoryEvent(Player player) {
        super(player);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
