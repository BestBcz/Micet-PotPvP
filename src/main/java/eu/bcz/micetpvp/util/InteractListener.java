package eu.bcz.micetpvp.util;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity.InteractAction;
import org.bukkit.entity.Player;

/** Consume only owned synthetic IDs. Forward vanilla entity interactions untouched. */
public final class InteractListener extends PacketListenerAbstract {
    @FunctionalInterface
    public interface Handler {
        boolean consume(Player player, int entityId, InteractAction action);
    }

    private final Handler handler;

    private InteractListener(PacketListenerPriority priority, Handler handler) {
        super(priority);
        this.handler = handler;
    }

    public static InteractListener register(PacketListenerPriority priority, Handler handler) {
        InteractListener listener = new InteractListener(priority, handler);
        PacketEvents.getAPI().getEventManager().registerListener(listener);
        return listener;
    }

    @Override public void onPacketReceive(PacketReceiveEvent event) {
        if (event.isCancelled() || event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) return;
        Player player = event.getPlayer();
        if (player == null) return;
        var packet = new WrapperPlayClientInteractEntity(event);
        if (handler.consume(player, packet.getEntityId(), packet.getAction())) event.setCancelled(true);
    }
}
