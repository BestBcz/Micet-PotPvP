package eu.revils.revilspvp.kt.protocol.event;

import lombok.Getter;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class ServerLaggedOutEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    @Getter private final int averagePing;

    public ServerLaggedOutEvent(int averagePing) {
        super(true);
        this.averagePing = averagePing;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
