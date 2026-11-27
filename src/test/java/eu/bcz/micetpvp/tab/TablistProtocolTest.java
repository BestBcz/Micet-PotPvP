package eu.bcz.micetpvp.tab;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.reflect.StructureModifier;
import eu.bcz.micetpvp.MicetPvP;
import net.minecraft.server.v1_7_R4.*;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import net.minecraft.util.com.mojang.authlib.properties.Property;
import net.minecraft.util.io.netty.buffer.ByteBuf;
import net.minecraft.util.io.netty.buffer.Unpooled;
import net.minecraft.util.io.netty.channel.*;
import net.minecraft.util.io.netty.channel.embedded.EmbeddedChannel;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.junit.*;
import org.spigotmc.ProtocolInjector;

import java.lang.reflect.Field;
import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Exercises the native queue/encoder and a client model retaining both profiles and entities. */
public class TablistProtocolTest {
    private Object previousServer;
    private MicetPvP plugin;
    private final List<CraftPlayer> online = new ArrayList<>();
    private Viewer alice, bob;

    @Before public void setup() throws Exception {
        previousServer = field(Bukkit.class, "server").get(null);
        CraftServer server = allocate(CraftServer.class);
        DedicatedServer console = allocate(DedicatedServer.class);
        field(MinecraftServer.class, "primaryThread").set(console, Thread.currentThread());
        field(CraftServer.class, "console").set(server, console);
        field(CraftServer.class, "playerView").set(server, online);
        field(CraftServer.class, "serverVersion").set(server, "Test server (MC: 1.7.10)");
        field(CraftServer.class, "bukkitVersion").set(server, "1.7.10-R0.1-SNAPSHOT");
        field(Bukkit.class, "server").set(null, server);
        plugin = allocate(MicetPvP.class);
        alice = player("Alice");
        bob = player("Bob");
    }

    @After public void cleanup() throws Exception {
        field(Bukkit.class, "server").set(null, previousServer);
    }

    @Test public void initializationKeepsSelfAndOpponentProfilesForLateSkinReadsInEitherJoinOrder() throws Exception {
        for (Viewer viewer : Arrays.asList(alice, bob)) {
            Viewer target = viewer == alice ? bob : alice;
            try (Wire wire = new Wire(viewer)) {
                wire.add(viewer.profile());
                wire.add(target.profile());
                Info self = wire.client.infos.get(viewer.id);
                Info opponent = wire.client.infos.get(target.id);
                wire.update(frame());
                assertEquals(2, wire.client.infos.size());
                assertEquals(2, wire.client.visible().size());
                wire.send(spawn(target.profile(), 42));
                for (int i = 0; i < 100; i++) wire.tick();
                assertSame(self, wire.client.infos.get(viewer.id));
                assertSame(opponent, wire.client.infos.get(target.id));
                assertEquals("skin-Alice", wire.client.skin(alice.id));
                assertEquals("skin-Bob", wire.client.skin(bob.id));
                assertEquals("signed-Bob", wire.client.infos.get(bob.id).profile.getProperties()
                        .get("textures").iterator().next().getSignature());
                assertEquals(target.id, wire.client.entities.get(42));
                assertEquals("Only header/footer may be emitted", 1, wire.emitted.size());
                assertTrue(wire.emitted.get(0) instanceof ProtocolInjector.PacketTabHeader);
            }
        }
    }

    @Test public void nativeProfilesRemainWhileEntityOnlyHidingWorldChangesAndRepeatedSpawnsChangeEntities() throws Exception {
        try (Wire wire = new Wire(alice)) {
            wire.add(alice.profile()); wire.add(bob.profile()); wire.update(frame());
            Info original = wire.client.infos.get(bob.id);
            for (int round = 0; round < 5; round++) {
                wire.send(spawn(bob.profile(), 42));
                wire.send(new PacketPlayOutEntityDestroy(42));
                assertFalse(wire.client.entities.containsKey(42));
                assertSame(original, wire.client.infos.get(bob.id));
                wire.send(new PacketPlayOutRespawn(0, EnumDifficulty.EASY, WorldType.NORMAL, EnumGamemode.SURVIVAL));
                assertSame(original, wire.client.infos.get(bob.id));
                wire.send(spawn(bob.profile(), 42));
                wire.tick(); wire.tick();
                assertEquals("skin-Bob", wire.client.skin(bob.id));
                assertEquals(2, wire.client.visible().size());
            }
            assertEquals(1, wire.emitted.size());
        }
    }

    @Test public void nativeVanishSkinReplacementAndQuitPacketsKeepTheirOriginalMeaning() throws Exception {
        try (Wire wire = new Wire(alice)) {
            wire.add(alice.profile()); wire.add(bob.profile()); wire.update(frame());
            wire.send(spawn(bob.profile(), 42));
            wire.send(new PacketPlayOutEntityDestroy(42));
            wire.send(TablistPackets.info(bob.profile(), "Bob", 0, 4));
            assertNull(wire.client.infos.get(bob.id));
            for (int i = 0; i < 20; i++) wire.tick();
            assertNull("Tab refresh must not reveal vanished players", wire.client.infos.get(bob.id));
            GameProfile changed = profile(bob.id, "Bob", "replacement-skin");
            wire.add(changed);
            wire.send(spawn(changed, 42));
            assertEquals("replacement-skin", wire.client.skin(bob.id));
            wire.send(TablistPackets.info(changed, "Renamed", 0, 3));
            PacketPlayOutPlayerInfo mode = TablistPackets.info(changed, "Bob", 0, 1);
            field(PacketPlayOutPlayerInfo.class, "gamemode").setInt(mode, 3);
            wire.send(mode);
            wire.send(TablistPackets.info(changed, "Bob", 99, 2));
            assertEquals("Renamed", wire.client.infos.get(bob.id).display);
            assertEquals(3, wire.client.infos.get(bob.id).gamemode);
            assertEquals(99, wire.client.infos.get(bob.id).ping);
            wire.packets.forget(bob);
            assertNotNull("Only the server removes a disconnecting target's native profile", wire.client.infos.get(bob.id));
            wire.send(new PacketPlayOutEntityDestroy(42));
            wire.send(TablistPackets.info(changed, "Bob", 0, 4));
            assertFalse(wire.client.infos.containsKey(bob.id));
            assertEquals("skin-Alice", wire.client.skin(alice.id));
        }
    }

    @Test public void largeNativeListsKeepTheirOriginalSortTeamsAndSkinsWithoutVirtualRows() throws Exception {
        try (Wire wire = new Wire(alice)) {
            wire.add(alice.profile());
            List<Info> real = new ArrayList<>();
            for (int i = 0; i < 100; i++) {
                String name = i == 0 ? "000First" : i == 1 ? "_Underscore" : String.format(Locale.ROOT, "Player%03d", i);
                GameProfile profile = profile(UUID.randomUUID(), name, "skin" + i);
                PacketPlayOutPlayerInfo add = TablistPackets.info(profile, "Real " + i, i, 0);
                field(PacketPlayOutPlayerInfo.class, "gamemode").setInt(add, i % 4);
                wire.send(add);
                if (i % 3 != 0) {
                    ScoreboardTeam team = new ScoreboardTeam(new Scoreboard(), i % 3 == 1 ? "!early" : "staff");
                    team.setPrefix("Staff ");
                    team.getPlayerNameSet().add(name);
                    wire.send(new PacketPlayOutScoreboardTeam(team, 0));
                }
                real.add(wire.client.infos.get(profile.getId()));
            }
            Map<String, String> originalTeams = new HashMap<>(wire.client.membership);
            List<Info> originalVisible = new ArrayList<>(wire.client.visible());
            TabFrame.Builder builder = new TabFrame.Builder(true, new TablistSettings(new YamlConfiguration()));
            for (int x = 0; x < 4; x++) for (int y = 0; y < 20; y++) builder.set(x, y, "Cell " + x + ":" + y);
            TabFrame frame = builder.build();
            wire.update(frame);
            List<Info> visible = wire.client.visible();
            assertEquals(101, wire.client.infos.size());
            assertEquals(80, visible.size());
            assertEquals(4, wire.client.columns());
            assertEquals(20, wire.client.rows());
            assertEquals(originalVisible, visible);
            for (Info info : visible) assertFalse(info.profile.getName().startsWith("!mt"));
            for (Info info : real) assertSame(info, wire.client.infos.get(info.profile.getId()));
            assertEquals(originalTeams, wire.client.membership);
            wire.update(builder.set(3, 19, "Changed").build());
            assertEquals(originalVisible, wire.client.visible());
            assertEquals("Micet REv2", wire.client.header);
            assertFalse(wire.client.footer.contains("Cell"));
            assertEquals(originalTeams, wire.client.membership);
            assertEquals(1, wire.emitted.size());
        }
    }

    @Test public void botProfilesRemainVisibleInNativeListAndAvailableForEntitySkinReads() throws Exception {
        try (Wire wire = new Wire(alice)) {
            GameProfile bot = profile(UUID.randomUUID(), "MineralBot", "bot-skin");
            wire.add(alice.profile()); wire.add(bot); wire.update(frame());
            wire.send(spawn(bot, 7));
            for (int i = 0; i < 50; i++) wire.tick();
            assertEquals("bot-skin", wire.client.skin(bot.getId()));
            assertTrue(wire.client.visible().contains(wire.client.infos.get(bot.getId())));
            assertEquals(bot.getId(), wire.client.entities.get(7));
        }
    }

    @Test public void shuttingDownModernTabOnlyClearsHeaderFooterAndLeavesNativeProfilesAlone() throws Exception {
        try (Wire wire = new Wire(alice)) {
            wire.add(alice.profile()); wire.add(bob.profile()); wire.update(frame());
            Info self = wire.client.infos.get(alice.id), target = wire.client.infos.get(bob.id);
            wire.emitted.clear();
            Field manager = field(ProtocolLibrary.class, "manager");
            Object previous = manager.get(null);
            ProtocolManager protocol = mock(ProtocolManager.class);
            manager.set(null, protocol);
            try { wire.packets.close(); wire.tick(); }
            finally { manager.set(null, previous); }
            verify(protocol).removePacketListener(wire.packets);
            assertEquals(1, wire.emitted.size());
            assertEquals(2, wire.client.infos.size());
            assertSame(self, wire.client.infos.get(alice.id));
            assertSame(target, wire.client.infos.get(bob.id));
            assertEquals("", wire.client.header);
            assertEquals("", wire.client.footer);
        }
    }

    @Test public void modernRankDisplaySyncUpdatesOnlyDisplayNamesWithoutTouchingSkinsTeamsOrSendingDuplicates() throws Exception {
        try (Wire wire = new Wire(alice)) {
            wire.add(alice.profile());
            wire.add(bob.profile());
            ScoreboardTeam team = new ScoreboardTeam(new Scoreboard(), "staff");
            team.setPrefix("Staff ");
            team.getPlayerNameSet().add("Bob");
            wire.send(new PacketPlayOutScoreboardTeam(team, 0));
            wire.send(spawn(bob.profile(), 42));

            Info self = wire.client.infos.get(alice.id);
            Info target = wire.client.infos.get(bob.id);
            TabFrame initial = new TabFrame.Builder(true, new TablistSettings(new YamlConfiguration()))
                    .modernDisplay(alice.profile(), "\u00a7fAlice")
                    .modernDisplay(bob.profile(), "\u00a7c\u00a7lBob")
                    .build();
            wire.update(initial);

            assertSame(self, wire.client.infos.get(alice.id));
            assertSame(target, wire.client.infos.get(bob.id));
            assertEquals("skin-Alice", wire.client.skin(alice.id));
            assertEquals("skin-Bob", wire.client.skin(bob.id));
            assertEquals("staff", wire.client.membership.get("Bob"));
            assertEquals("Alice", wire.client.infos.get(alice.id).display);
            assertEquals("Bob", wire.client.infos.get(bob.id).display);
            assertTrue(wire.client.infos.get(alice.id).displayJson.contains("\"color\":\"white\""));
            assertTrue(wire.client.infos.get(bob.id).displayJson.contains("\"color\":\"red\""));
            assertTrue(wire.client.infos.get(bob.id).displayJson.contains("\"bold\":true"));
            assertEquals(3, wire.emitted.size()); // 1 header/footer + 2 UPDATE_DISPLAY_NAME

            wire.emitted.clear();
            wire.update(initial);
            assertTrue("Unchanged modern frame must not spam packets", wire.emitted.isEmpty());

            TabFrame rankChanged = new TabFrame.Builder(true, new TablistSettings(new YamlConfiguration()))
                    .modernDisplay(alice.profile(), "\u00a7fAlice")
                    .modernDisplay(bob.profile(), "\u00a75\u00a7oBob")
                    .build();
            wire.update(rankChanged);
            assertEquals("Only the changed target should receive UPDATE_DISPLAY_NAME", 1, wire.emitted.size());
            assertTrue(wire.client.infos.get(bob.id).displayJson.contains("\"color\":\"dark_purple\""));
            assertTrue(wire.client.infos.get(bob.id).displayJson.contains("\"italic\":true"));

            // Vanish and re-appear: native packets pass untouched, cache invalidates, next update restores color.
            wire.emitted.clear();
            wire.send(TablistPackets.info(bob.profile(), "Bob", 0, 4));
            assertNull(wire.client.infos.get(bob.id));
            wire.add(bob.profile());
            assertNull(wire.client.infos.get(bob.id).display);
            wire.update(rankChanged);
            assertEquals(1, wire.emitted.size());
            assertEquals("Bob", wire.client.infos.get(bob.id).display);
            assertTrue(wire.client.infos.get(bob.id).displayJson.contains("\"color\":\"dark_purple\""));
        }
    }

    @Test public void shuttingDownModernTabWithRankDisplaysResetsDisplayNamesAndKeepsNativeProfiles() throws Exception {
        try (Wire wire = new Wire(alice)) {
            wire.add(alice.profile());
            wire.add(bob.profile());
            Info self = wire.client.infos.get(alice.id);
            Info target = wire.client.infos.get(bob.id);
            TabFrame frame = new TabFrame.Builder(true, new TablistSettings(new YamlConfiguration()))
                    .modernDisplay(alice.profile(), "\u00a7fAlice")
                    .modernDisplay(bob.profile(), "\u00a7cBob")
                    .build();
            wire.update(frame);
            assertEquals("Bob", target.display);
            wire.emitted.clear();

            Field manager = field(ProtocolLibrary.class, "manager");
            Object previous = manager.get(null);
            ProtocolManager protocol = mock(ProtocolManager.class);
            manager.set(null, protocol);
            try { wire.packets.close(); wire.tick(); }
            finally { manager.set(null, previous); }

            verify(protocol).removePacketListener(wire.packets);
            assertEquals(3, wire.emitted.size()); // 2 UPDATE_DISPLAY_NAME(null) + 1 header/footer clear
            assertEquals(2, wire.client.infos.size());
            assertSame(self, wire.client.infos.get(alice.id));
            assertSame(target, wire.client.infos.get(bob.id));
            assertNull(self.display);
            assertNull(target.display);
            assertEquals("skin-Bob", wire.client.skin(bob.id));
            assertEquals("", wire.client.header);
            assertEquals("", wire.client.footer);
        }
    }

    private TabFrame frame() { return new TabFrame.Builder(true, new TablistSettings(new YamlConfiguration())).build(); }

    private Viewer player(String name) throws Exception {
        Viewer viewer = allocate(Viewer.class);
        viewer.id = UUID.randomUUID(); viewer.name = name;
        viewer.handle = allocate(EntityPlayer.class);
        field(Entity.class, "bukkitEntity").set(viewer.handle, viewer);
        field(EntityHuman.class, "i").set(viewer.handle, profile(viewer.id, name, "skin-" + name));
        online.add(viewer);
        return viewer;
    }

    private static GameProfile profile(UUID id, String name, String texture) {
        GameProfile profile = new GameProfile(id, name);
        profile.getProperties().put("textures", new Property("textures", texture, "signed-" + name));
        return profile;
    }

    private static PacketPlayOutNamedEntitySpawn spawn(GameProfile profile, int id) throws Exception {
        PacketPlayOutNamedEntitySpawn packet = new PacketPlayOutNamedEntitySpawn();
        field(PacketPlayOutNamedEntitySpawn.class, "a").setInt(packet, id);
        field(PacketPlayOutNamedEntitySpawn.class, "b").set(packet, profile);
        DataWatcher watcher = new DataWatcher((Entity) null);
        watcher.a(0, (byte) 0);
        field(PacketPlayOutNamedEntitySpawn.class, "i").set(packet, watcher);
        return packet;
    }

    public static class Viewer extends CraftPlayer {
        UUID id; String name; EntityPlayer handle;
        public Viewer() { super(null, null); }
        @Override public UUID getUniqueId() { return id; }
        @Override public String getName() { return name; }
        @Override public EntityPlayer getHandle() { return handle; }
        @Override public boolean isOnline() { return true; }
        GameProfile profile() { return handle.getProfile(); }
    }

    private final class Wire implements AutoCloseable {
        final NetworkManager network = new NetworkManager(false);
        final EmbeddedChannel channel;
        final TablistPackets packets;
        final Viewer viewer;
        final Client client = new Client();
        final List<Packet> emitted = new ArrayList<>();

        Wire(Viewer viewer) throws Exception {
            this.viewer = viewer;
            channel = new EmbeddedChannel(new PacketEncoder(NetworkManager.h), new ChannelOutboundHandlerAdapter() {
                @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
                    Packet packet = (Packet) message;
                    PacketEvent event = PacketEvent.fromServer(viewer, new PacketContainer(type(packet), packet,
                            new StructureModifier<Object>(packet.getClass()).withTarget(packet)), viewer);
                    packets.onPacketSending(event);
                    assertFalse("Native modern packets must pass unchanged", event.isCancelled());
                    assertSame(packet, event.getPacket().getHandle());
                    ctx.write(message, promise);
                }
            });
            channel.attr(NetworkManager.d).set(EnumProtocol.PLAY);
            channel.attr(NetworkManager.f).set(EnumProtocol.PLAY.b(false));
            channel.attr(NetworkManager.protocolVersion).set(47);
            field(NetworkManager.class, "m").set(network, channel);
            PlayerConnection connection = allocate(PlayerConnection.class);
            field(PlayerConnection.class, "networkManager").set(connection, network);
            viewer.handle.playerConnection = connection;
            packets = new TablistPackets(plugin, (recipient, packet) -> {
                if (recipient != viewer) return;
                emitted.add(packet);
                if (packet instanceof ProtocolInjector.PacketTabHeader) {
                    PacketDataSerializer data = new PacketDataSerializer(Unpooled.buffer(), 47);
                    try { packet.b(data); client.accept(packet.getClass(), data); }
                    catch (Exception e) { throw new AssertionError(e); }
                    finally { data.release(); }
                } else network.handle(packet);
            });
        }

        void add(GameProfile profile) throws Exception { send(TablistPackets.info(profile, profile.getName(), 35, 0)); }
        void send(Packet packet) throws Exception { network.handle(packet); tick(); }
        void update(TabFrame frame) throws Exception { packets.update(viewer, frame); tick(); }
        void tick() throws Exception {
            channel.runPendingTasks(); channel.checkException();
            ByteBuf buffer;
            while ((buffer = (ByteBuf) channel.readOutbound()) != null) {
                PacketDataSerializer data = new PacketDataSerializer(buffer, 47);
                try { client.accept((Class<?>) EnumProtocol.PLAY.b(false).get(data.a()), data); }
                finally { buffer.release(); }
            }
        }
        @Override public void close() throws Exception {
            packets.forget(viewer);
            channel.finish(); tick();
        }
    }

    private static PacketType type(Packet packet) {
        if (packet instanceof PacketPlayOutPlayerInfo) return PacketType.Play.Server.PLAYER_INFO;
        if (packet instanceof PacketPlayOutEntityDestroy) return PacketType.Play.Server.ENTITY_DESTROY;
        if (packet instanceof PacketPlayOutRespawn) return PacketType.Play.Server.RESPAWN;
        if (packet instanceof PacketPlayOutScoreboardTeam) return PacketType.Play.Server.SCOREBOARD_TEAM;
        return PacketType.Play.Server.NAMED_ENTITY_SPAWN;
    }

    private static final class Info {
        final GameProfile profile;
        int gamemode, ping;
        String display;
        String displayJson;
        Info(GameProfile profile) { this.profile = profile; }
    }

    /** Mirrors 1.8.9's separate entity map, lazy skin lookup, team sort and first-80 rendering. */
    private static final class Client {
        final Map<UUID, Info> infos = new HashMap<>();
        final Map<Integer, UUID> entities = new HashMap<>();
        final Map<String, String> membership = new HashMap<>();
        String header = "", footer = "";

        void accept(Class<?> type, PacketDataSerializer data) throws Exception {
            if (type == PacketPlayOutPlayerInfo.class) {
                int action = data.a(); assertEquals(1, data.a());
                UUID id = new UUID(data.readLong(), data.readLong());
                if (action == 4) { infos.remove(id); return; }
                Info info = infos.get(id);
                if (action == 0) {
                    GameProfile profile = new GameProfile(id, data.c(16));
                    int properties = data.a();
                    for (int i = 0; i < properties; i++) {
                        String name = data.c(32767), value = data.c(32767);
                        String signature = data.readBoolean() ? data.c(32767) : null;
                        profile.getProperties().put(name, new Property(name, value, signature));
                    }
                    info = new Info(profile);
                    info.gamemode = data.a(); info.ping = data.a();
                    if (data.readBoolean()) {
                        info.displayJson = data.c(32767);
                        info.display = ChatSerializer.a(info.displayJson).c();
                    } else {
                        info.displayJson = null;
                        info.display = null;
                    }
                    infos.put(id, info);
                } else if (action == 1 || action == 2) {
                    int value = data.a();
                    if (info != null) { if (action == 1) info.gamemode = value; else info.ping = value; }
                } else if (action == 3) {
                    String json = data.readBoolean() ? data.c(32767) : null;
                    String display = json != null ? ChatSerializer.a(json).c() : null;
                    if (info != null) {
                        info.displayJson = json;
                        info.display = display;
                    }
                }
            } else if (type == PacketPlayOutNamedEntitySpawn.class) {
                int entity = data.a();
                UUID id = new UUID(data.readLong(), data.readLong());
                assertNotNull("Spawn requires a native profile already present", infos.get(id));
                entities.put(entity, id);
                data.skipBytes(data.readableBytes());
            } else if (type == PacketPlayOutEntityDestroy.class) {
                int count = data.a();
                for (int i = 0; i < count; i++) entities.remove(data.a());
            } else if (type == PacketPlayOutRespawn.class) {
                entities.clear(); // The client's player-info map survives dimension/respawn changes.
                data.skipBytes(data.readableBytes());
            } else if (type == PacketPlayOutScoreboardTeam.class) {
                String team = data.c(16);
                int action = data.readByte();
                if (action == 0 || action == 2) {
                    data.c(32); data.c(16); data.c(16); data.readByte(); data.c(32); data.readByte();
                }
                if (action == 0 || action == 3 || action == 4) {
                    int count = data.a();
                    for (int i = 0; i < count; i++) {
                        String name = data.c(40);
                        if (action == 4) membership.remove(name); else membership.put(name, team);
                    }
                }
                if (action == 1) membership.values().removeIf(team::equals);
            } else if (type == ProtocolInjector.PacketTabHeader.class) {
                header = ChatColor.stripColor(ChatSerializer.a(data.c(32767)).c());
                footer = ChatColor.stripColor(ChatSerializer.a(data.c(32767)).c());
            } else fail("Unexpected packet " + type);
            assertEquals("All packet fields must be decoded", 0, data.readableBytes());
        }

        String skin(UUID id) {
            Info info = infos.get(id);
            if (info == null || info.profile.getProperties().get("textures").isEmpty()) return null;
            return info.profile.getProperties().get("textures").iterator().next().getValue();
        }

        List<Info> visible() {
            List<Info> sorted = new ArrayList<>(infos.values());
            sorted.sort(Comparator.comparingInt((Info info) -> info.gamemode == 3 ? 1 : 0)
                    .thenComparing(info -> membership.getOrDefault(info.profile.getName(), ""))
                    .thenComparing(info -> info.profile.getName()));
            return sorted.subList(0, Math.min(sorted.size(), 80));
        }
        int columns() {
            int size = visible().size(), columns = 1;
            while ((size + columns - 1) / columns > 20) columns++;
            return columns;
        }
        int rows() { return (visible().size() + columns() - 1) / columns(); }
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }
}
