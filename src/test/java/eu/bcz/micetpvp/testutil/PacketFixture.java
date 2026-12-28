package eu.bcz.micetpvp.testutil;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.github.retrooper.packetevents.impl.netty.NettyManagerImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.bukkit.entity.Player;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Use real PE codecs and buffers while isolating the Bukkit channel lookup. */
public final class PacketFixture extends PacketEventsAPI<Object> implements AutoCloseable {
    private final PacketEventsAPI<?> previous = PacketEvents.getAPI();
    private final NettyManager buffers = new NettyManagerImpl();
    private final PlayerManager players = mock(PlayerManager.class);

    public PacketFixture() {
        PacketEvents.setAPI(this);
        getSettings().reEncodeByDefault(false);
    }

    public static User user(Player player, int protocol) {
        return new User(null, ConnectionState.PLAY, ClientVersion.getById(protocol),
                new UserProfile(player == null ? null : player.getUniqueId(), player == null ? null : player.getName()));
    }

    public static final class Outbound extends PacketSendEvent {
        public Outbound(User user, PacketTypeCommon type, ServerVersion version, ByteBuf data) {
            super(type.getId(version.toClientVersion()), type, version, null, user, null, data);
        }
    }

    public void version(Player player, int protocol) {
        when(players.getClientVersion(same(player))).thenReturn(ClientVersion.getById(protocol));
    }

    @Override public ServerManager getServerManager() { return () -> ServerVersion.V_1_8_8; }
    @Override public PlayerManager getPlayerManager() { return players; }
    @Override public NettyManager getNettyManager() { return buffers; }
    @Override public ProtocolManager getProtocolManager() { return null; }
    @Override public ChannelInjector getInjector() { return null; }
    @Override public Object getPlugin() { return null; }
    @Override public boolean isLoaded() { return true; }
    @Override public void init() {}
    @Override public boolean isInitialized() { return true; }
    @Override public boolean isTerminated() { return false; }

    public static <T extends PacketWrapper<?>> T roundTrip(T packet) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            packet.setBuffer(buffer);
            packet.write();
            assertTrue(buffer.readableBytes() > 0);
            packet.read();
            assertEquals("Trailing bytes after R3 decode", 0, buffer.readableBytes());
            return packet;
        } finally {
            packet.setBuffer(null);
            buffer.release();
        }
    }

    @Override public void close() { PacketEvents.setAPI(previous); }
}
