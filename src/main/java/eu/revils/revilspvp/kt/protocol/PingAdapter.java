package eu.revils.revilspvp.kt.protocol;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import eu.bcz.micetpvp.MicetPvP;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.minecraft.server.v1_7_R4.MinecraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PingAdapter extends PacketAdapter implements Listener {
    private static final ConcurrentHashMap<UUID, PendingPing> callbacks = new ConcurrentHashMap<>();
    @Getter private static final ConcurrentHashMap<UUID, Integer> ping = new ConcurrentHashMap<>();
    @Getter private static final ConcurrentHashMap<UUID, Integer> lastReply = new ConcurrentHashMap<>();

    public PingAdapter() {
        super(MicetPvP.getInstance(), PacketType.Play.Server.KEEP_ALIVE, PacketType.Play.Client.KEEP_ALIVE);
    }

    @Override
    public void onPacketSending(PacketEvent event) {
        callbacks.put(event.getPlayer().getUniqueId(), new PendingPing(event.getPacket().getIntegers().read(0)));
    }

    @Override
    public void onPacketReceiving(PacketEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PendingPing pending = callbacks.get(uuid);
        if (pending != null && pending.id == event.getPacket().getIntegers().read(0) && callbacks.remove(uuid, pending)) {
            ping.put(uuid, (int) (System.currentTimeMillis() - pending.sendTime));
            lastReply.put(uuid, MinecraftServer.currentTick);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        ping.remove(uuid);
        lastReply.remove(uuid);
        callbacks.remove(uuid);
    }

    public static int averagePing() {
        long sum = 0;
        int count = 0;
        for (int value : ping.values()) {
            sum += value;
            count++;
        }
        return count == 0 ? 0 : (int) (sum / count);
    }

    @RequiredArgsConstructor
    private static final class PendingPing {
        private final int id;
        private final long sendTime = System.currentTimeMillis();
    }
}
