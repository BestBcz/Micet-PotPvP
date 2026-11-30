package eu.bcz.micetpvp.leaderboard;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.reflect.StructureModifier;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.elo.repository.EloRepository;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.util.ItemListener;
import net.minecraft.server.v1_7_R4.DataWatcher;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.EnumEntityUseAction;
import net.minecraft.server.v1_7_R4.NetworkManager;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketDataSerializer;
import net.minecraft.server.v1_7_R4.PacketPlayInUseEntity;
import net.minecraft.server.v1_7_R4.PacketPlayOutAttachEntity;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutSpawnEntity;
import net.minecraft.server.v1_7_R4.PacketPlayOutSpawnEntityLiving;
import net.minecraft.server.v1_7_R4.PlayerConnection;
import net.minecraft.server.v1_7_R4.WatchableObject;
import net.minecraft.util.io.netty.buffer.ByteBuf;
import net.minecraft.util.io.netty.buffer.Unpooled;
import net.minecraft.util.io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.util.io.netty.channel.embedded.EmbeddedChannel;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.kit;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.anyInt;
import static org.mockito.Mockito.*;

public class LeaderboardHologramInteractionTest {

    private Object previousServer;
    private Object previousPlugin;
    private List<KitType> previousKitTypes;
    private World world;
    private MicetPvP plugin;
    private LeaderboardHologramHandler handler;
    private LeaderboardHologramHandler.ActiveBoard board;
    private KitType kitA, kitB, kitC;
    private final List<Packet> emittedPackets = new ArrayList<>();

    @Before
    public void setup() throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        previousServer = serverField.get(null);
        CraftServer server = allocate(CraftServer.class);
        net.minecraft.server.v1_7_R4.DedicatedServer console = allocate(net.minecraft.server.v1_7_R4.DedicatedServer.class);
        field(net.minecraft.server.v1_7_R4.MinecraftServer.class, "primaryThread").set(console, Thread.currentThread());
        field(CraftServer.class, "console").set(server, console);
        field(CraftServer.class, "playerView").set(server, Collections.emptyList());
        serverField.set(null, server);

        Field instanceField = MicetPvP.class.getDeclaredField("instance");
        instanceField.setAccessible(true);
        previousPlugin = instanceField.get(null);

        world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Block air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);

        kitA = kit();
        set(kitA, "id", "NODEBUFF");
        set(kitA, "displayName", "NoDebuff");
        set(kitA, "supportsRanked", true);
        set(kitA, "sort", 1);

        kitB = kit();
        set(kitB, "id", "BUILDUHC");
        set(kitB, "displayName", "BuildUHC");
        set(kitB, "supportsRanked", true);
        set(kitB, "sort", 2);

        kitC = kit();
        set(kitC, "id", "SUMO");
        set(kitC, "displayName", "Sumo");
        set(kitC, "supportsRanked", true);
        set(kitC, "sort", 3);

        Field allTypesField = KitType.class.getDeclaredField("allTypes");
        allTypesField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<KitType> allTypes = (List<KitType>) allTypesField.get(null);
        previousKitTypes = new ArrayList<>(allTypes);
        allTypes.clear();
        allTypes.add(kitA);
        allTypes.add(kitB);
        allTypes.add(kitC);

        plugin = allocate(MicetPvP.class);
        EloHandler eloHandler = allocate(EloHandler.class);
        EloRepository eloRepository = mock(EloRepository.class);
        when(eloRepository.topElo(any(KitType.class))).thenReturn(Collections.emptyMap());
        set(eloHandler, "eloRepository", eloRepository);

        MatchHandler matchHandler = allocate(MatchHandler.class);
        set(matchHandler, "playingMatchCache", new LinkedHashMap<UUID, Match>());
        set(matchHandler, "spectatingMatchCache", new LinkedHashMap<UUID, Match>());

        LobbyHandler lobbyHandler = allocate(LobbyHandler.class);
        set(plugin, "eloHandler", eloHandler);
        set(plugin, "matchHandler", matchHandler);
        set(plugin, "lobbyHandler", lobbyHandler);
        instanceField.set(null, plugin);

        handler = new LeaderboardHologramHandler(plugin, (viewer, packet) -> emittedPackets.add(packet));
        set(handler, "refreshTicks", 200);
        set(handler, "switchCooldownTicks", 0);
        set(handler, "maxEntries", 10);
        set(handler, "entryFormat", "#{rank} {name} - {elo}");
        set(handler, "emptyFormat", "#{rank} ---");
        set(handler, "separator", "---");
        set(handler, "footer", "Refresh");
        set(handler, "switchHint", "Left-click: Previous | Right-click: Next");

        Location topLocation = new Location(world, 0.5D, 70.0D, 0.5D);
        board = new LeaderboardHologramHandler.ActiveBoard(
                "ranked", LeaderboardHologramHandler.BoardType.ROTATING,
                null, kitA, topLocation, "{kit} Top 10", new Object());
        board.hitbox = new RotatingBoardHitbox(topLocation, 3.22D);
        for (int i = 0; i < 14; i++) {
            board.textLines.add(new Object());
            board.lastLines.add("placeholder-" + i);
        }

        // Stub bridge.setText via reflection-free no-op: keep lastLines matching buildLines?
        // Actually set a lightweight bridge that ignores setText calls.
        Object stubBridge = allocate(Class.forName(
                "eu.bcz.micetpvp.leaderboard.LeaderboardHologramHandler$HolographicDisplaysBridge"));
        set(stubBridge, "setText", NoopTextLine.class.getMethod("setText", String.class));
        for (int i = 0; i < 14; i++) {
            board.textLines.set(i, new NoopTextLine());
        }
        set(handler, "bridge", stubBridge);

        @SuppressWarnings("unchecked")
        Map<String, LeaderboardHologramHandler.ActiveBoard> boards =
                (Map<String, LeaderboardHologramHandler.ActiveBoard>) field(LeaderboardHologramHandler.class, "activeBoards").get(handler);
        boards.put(board.id, board);

        @SuppressWarnings("unchecked")
        Map<Integer, LeaderboardHologramHandler.ActiveBoard> idMap =
                (Map<Integer, LeaderboardHologramHandler.ActiveBoard>) field(LeaderboardHologramHandler.class, "entityIdToBoard").get(handler);
        for (int id : board.hitbox.getAllEntityIds()) {
            idMap.put(id, board);
        }
    }

    @After
    public void cleanup() throws Exception {
        Field allTypesField = KitType.class.getDeclaredField("allTypes");
        allTypesField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<KitType> allTypes = (List<KitType>) allTypesField.get(null);
        allTypes.clear();
        allTypes.addAll(previousKitTypes);

        field(MicetPvP.class, "instance").set(null, previousPlugin);
        field(Bukkit.class, "server").set(null, previousServer);
    }

    @Test
    public void modernClientReceivesInvisibleArmorStandsAndZeroWitherSkulls() throws Exception {
        Viewer player18 = viewer(47, new Location(world, 0.5D, 68.0D, 4.5D));
        emittedPackets.clear();

        handler.syncHitboxesForPlayer(player18, false);

        assertFalse("1.8 viewer must receive hitbox spawn packets", emittedPackets.isEmpty());
        for (Packet packet : emittedPackets) {
            assertFalse("Must never emit WitherSkull / SpawnEntity packet", packet instanceof PacketPlayOutSpawnEntity);
            assertFalse("Must never emit AttachEntity packet", packet instanceof PacketPlayOutAttachEntity);
            assertTrue("All spawns must be SpawnEntityLiving", packet instanceof PacketPlayOutSpawnEntityLiving);

            ByteBuf buf = Unpooled.buffer();
            PacketDataSerializer out = new PacketDataSerializer(buf, 47);
            packet.b(out);

            PacketDataSerializer in = new PacketDataSerializer(buf, 47);
            int entityId = in.a();
            int type = in.readByte() & 0xFF;
            in.readInt(); // x
            in.readInt(); // y
            in.readInt(); // z
            in.readByte(); // yaw
            in.readByte(); // pitch
            in.readByte(); // headPitch
            in.readShort(); // vx
            in.readShort(); // vy
            in.readShort(); // vz
            @SuppressWarnings("unchecked")
            List<WatchableObject> meta = DataWatcher.b(in);
            assertEquals("Entire 1.8 packet must decode cleanly", 0, in.readableBytes());
            assertTrue(entityId > 0);
            assertEquals("1.8 hitbox must be native ArmorStand (type 30)", RotatingBoardHitbox.TYPE_ARMOR_STAND_1_8, type);
            assertEquals((byte) 0x20, ((Byte) findMeta(meta, 0)).byteValue());
            assertNull("Index 10 must stay unset to avoid 1.7 HolographicDisplays getString(10) ClassCastException",
                    findMeta(meta, 10));
            DataWatcher rawWatcher = (DataWatcher) field(PacketPlayOutSpawnEntityLiving.class, "l").get(packet);
            @SuppressWarnings("unchecked")
            List<WatchableObject> rawEntries = rawWatcher.c();
            assertNull("Raw DataWatcher index 10 must be absent for 1.7 ProtocolLib listeners",
                    findMeta(rawEntries, 10));
            buf.release();
        }
    }

    @Test
    public void legacyClientReceivesInvisibleSlimesWithoutWitherSkulls() throws Exception {
        Viewer player17 = viewer(5, new Location(world, 0.5D, 68.0D, 4.5D));
        emittedPackets.clear();

        handler.syncHitboxesForPlayer(player17, false);

        assertEquals("3 stacked Slimes cover the 3.22-block board height", 3, emittedPackets.size());
        for (Packet packet : emittedPackets) {
            assertFalse("Must never emit WitherSkull / SpawnEntity packet", packet instanceof PacketPlayOutSpawnEntity);
            assertFalse("Must never emit AttachEntity packet", packet instanceof PacketPlayOutAttachEntity);
            assertTrue(packet instanceof PacketPlayOutSpawnEntityLiving);

            ByteBuf buf = Unpooled.buffer();
            PacketDataSerializer out = new PacketDataSerializer(buf, 5);
            packet.b(out);

            PacketDataSerializer in = new PacketDataSerializer(buf, 5);
            int entityId = in.a();
            int type = in.readByte() & 0xFF;
            in.readInt();
            in.readInt();
            in.readInt();
            in.readByte();
            in.readByte();
            in.readByte();
            in.readShort();
            in.readShort();
            in.readShort();
            @SuppressWarnings("unchecked")
            List<WatchableObject> meta = DataWatcher.b(in);
            assertEquals("Entire 1.7 packet must decode cleanly", 0, in.readableBytes());
            assertTrue(entityId > 0);
            assertEquals("1.7 hitbox must be Slime (type 55)", RotatingBoardHitbox.TYPE_SLIME, type);
            assertEquals((byte) 0x20, ((Byte) findMeta(meta, 0)).byteValue());
            assertEquals((byte) 2, ((Byte) findMeta(meta, 16)).byteValue());
            buf.release();
        }

        // Moving out of despawn range destroys the exact spawned IDs cleanly.
        emittedPackets.clear();
        player17.loc = new Location(world, 100.0D, 68.0D, 100.0D);
        handler.syncHitboxesForPlayer(player17, false);
        assertEquals(1, emittedPackets.size());
        assertTrue(emittedPackets.get(0) instanceof PacketPlayOutEntityDestroy);
    }

    @Test
    public void billboardRaycastSupportsMediumRangeWideTextEdgesAndOcclusion() {
        // 4.5 blocks away (beyond 3-block entity reach), aiming at right text edge (+1.4 blocks)
        Location eye = new Location(world, 0.5D, 68.5D, 5.0D);
        Vector toWideEdge = new Vector(1.4D, 0.0D, -4.5D).normalize();
        eye.setDirection(toWideEdge);
        assertTrue("Wide text edge at 4.5 blocks must hit",
                board.hitbox.intersectBillboard(eye, RotatingBoardHitbox.MAX_RAYCAST_DISTANCE) > 0.0D);

        // Looking from side (+X) toward board
        Location sideEye = new Location(world, 5.0D, 68.5D, 0.5D);
        sideEye.setDirection(new Vector(-4.5D, 0.0D, 1.3D).normalize());
        assertTrue("Rotated billboard from side angle must hit",
                board.hitbox.intersectBillboard(sideEye, RotatingBoardHitbox.MAX_RAYCAST_DISTANCE) > 0.0D);

        // Beyond max distance (7 blocks) -> miss
        Location farEye = new Location(world, 0.5D, 68.5D, 7.5D);
        farEye.setDirection(new Vector(0.0D, 0.0D, -1.0D));
        assertTrue(board.hitbox.intersectBillboard(farEye, RotatingBoardHitbox.MAX_RAYCAST_DISTANCE) < 0.0D);

        // Occluded by a solid wall at z = 3 -> miss
        Block stone = mock(Block.class);
        when(stone.getType()).thenReturn(Material.STONE);
        when(world.getBlockAt(0, 68, 3)).thenReturn(stone);
        Location blockedEye = new Location(world, 0.5D, 68.5D, 5.0D);
        blockedEye.setDirection(new Vector(0.0D, 0.0D, -1.0D));
        assertTrue("Solid wall between player and board must block raycast",
                board.hitbox.intersectBillboard(blockedEye, RotatingBoardHitbox.MAX_RAYCAST_DISTANCE) < 0.0D);
    }

    @Test
    public void useEntityHandlesLeftRightAnd18InteractAtWithDedupAndLobbyItemSuppression() throws Exception {
        Viewer player = viewer(47, new Location(world, 0.5D, 68.0D, 3.0D));
        int targetId = board.hitbox.getAllEntityIds().get(0);

        // 1.8 right-click sends INTERACT_AT (action == null) followed immediately by INTERACT
        PacketEvent interactAt = useEntityEvent(player, targetId, null);
        handler.handleUseEntityPacket(interactAt);
        assertTrue("Synthetic hitbox packet must be cancelled", interactAt.isCancelled());
        assertEquals("Right-click advances to NEXT kit", kitB, board.currentKitType);

        // Immediate companion INTERACT packet must be deduplicated (still cancelled, no double flip)
        PacketEvent interact = useEntityEvent(player, targetId, EnumEntityUseAction.INTERACT);
        handler.handleUseEntityPacket(interact);
        assertTrue(interact.isCancelled());
        assertEquals("INTERACT_AT + INTERACT pair must flip only once", kitB, board.currentKitType);

        // Verify ItemListener cooldown was armed to suppress opening lobby GUI
        @SuppressWarnings("unchecked")
        Map<UUID, Long> cooldowns = (Map<UUID, Long>) field(ItemListener.class, "canUseButton").get(null);
        assertTrue("Lobby item cooldown must be armed after right-click",
                cooldowns.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis());

        // Clear per-player dedup timestamp to test left-click (ATTACK -> PREVIOUS)
        @SuppressWarnings("unchecked")
        Map<UUID, Long> lastClicks = (Map<UUID, Long>) field(LeaderboardHologramHandler.class, "lastBoardClickNanos").get(handler);
        lastClicks.clear();

        PacketEvent attack = useEntityEvent(player, targetId, EnumEntityUseAction.ATTACK);
        handler.handleUseEntityPacket(attack);
        assertTrue(attack.isCancelled());
        assertEquals("Left-click moves to PREVIOUS kit", kitA, board.currentKitType);

        // Companion ARM_SWING right after ATTACK must not double-flip
        player.eye = lookingAtBoard(4.5D);
        handler.onPlayerAnimation(new PlayerAnimationEvent(player));
        assertEquals("Companion arm swing must be deduplicated", kitA, board.currentKitType);
    }

    @Test
    public void raycastClickSwitchesFromMediumRangeAndIgnoresPunchingOtherPlayers() throws Exception {
        Viewer player = viewer(5, new Location(world, 0.5D, 67.0D, 5.0D));
        player.eye = lookingAtBoard(5.0D);

        // Punching another real entity (not a board hitbox) suppresses the paired arm swing
        PacketEvent punchOtherPlayer = useEntityEvent(player, 999_999, EnumEntityUseAction.ATTACK);
        handler.handleUseEntityPacket(punchOtherPlayer);
        assertFalse("Non-board entity packet must not be cancelled", punchOtherPlayer.isCancelled());
        handler.onPlayerAnimation(new PlayerAnimationEvent(player));
        assertEquals("Punching another player must not flip board behind them", kitA, board.currentKitType);

        // Clear suppression and swing directly at board from 5 blocks away -> PREVIOUS (kitC)
        @SuppressWarnings("unchecked")
        Map<UUID, Long> otherClicks = (Map<UUID, Long>) field(LeaderboardHologramHandler.class, "lastOtherEntityClickNanos").get(handler);
        otherClicks.clear();
        handler.onPlayerAnimation(new PlayerAnimationEvent(player));
        assertEquals("Raycast left-click should flip to previous kit", kitC, board.currentKitType);

        // Clear dedup and right-click in air with lobby item -> NEXT (kitA) + cancelled
        @SuppressWarnings("unchecked")
        Map<UUID, Long> lastClicks = (Map<UUID, Long>) field(LeaderboardHologramHandler.class, "lastBoardClickNanos").get(handler);
        lastClicks.clear();
        PlayerInteractEvent rightClick = new PlayerInteractEvent(
                player, Action.RIGHT_CLICK_AIR, new ItemStack(Material.DIAMOND_SWORD), null, null);
        handler.onPlayerInteract(rightClick);
        assertTrue(rightClick.isCancelled());
        assertEquals("Raycast right-click should flip to next kit", kitA, board.currentKitType);
    }

    private Location lookingAtBoard(double z) {
        Location eye = new Location(world, 0.5D, 68.5D, z);
        eye.setDirection(new Vector(0.0D, 0.0D, -1.0D));
        return eye;
    }

    private static PacketEvent useEntityEvent(Player player, int entityId, EnumEntityUseAction action) throws Exception {
        PacketPlayInUseEntity packet = new PacketPlayInUseEntity();
        field(PacketPlayInUseEntity.class, "a").setInt(packet, entityId);
        field(PacketPlayInUseEntity.class, "action").set(packet, action);
        PacketContainer container = new PacketContainer(PacketType.Play.Client.USE_ENTITY, packet,
                new StructureModifier<Object>(PacketPlayInUseEntity.class).withTarget(packet));
        return PacketEvent.fromClient(player, container, player);
    }

    private static Object findMeta(List<WatchableObject> meta, int index) {
        for (WatchableObject obj : meta) {
            if (obj.a() == index) {
                return obj.b();
            }
        }
        return null;
    }

    private Viewer viewer(int protocolVersion, Location loc) throws Exception {
        Viewer v = allocate(Viewer.class);
        v.id = UUID.randomUUID();
        v.name = "Tester" + protocolVersion;
        v.loc = loc;
        v.eye = loc.clone().add(0.0D, 1.62D, 0.0D);
        v.handle = allocate(EntityPlayer.class);

        NetworkManager network = new NetworkManager(false);
        EmbeddedChannel channel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
        channel.attr(NetworkManager.protocolVersion).set(protocolVersion);
        field(NetworkManager.class, "m").set(network, channel);
        PlayerConnection conn = allocate(PlayerConnection.class);
        field(PlayerConnection.class, "networkManager").set(conn, network);
        v.handle.playerConnection = conn;
        return v;
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    public static final class NoopTextLine {
        public void setText(String text) {
        }
    }

    public static class Viewer extends CraftPlayer {
        UUID id;
        String name;
        EntityPlayer handle;
        Location loc;
        Location eye;

        public Viewer() {
            super(null, null);
        }

        @Override public UUID getUniqueId() { return id; }
        @Override public String getName() { return name; }
        @Override public EntityPlayer getHandle() { return handle; }
        @Override public boolean isOnline() { return true; }
        @Override public boolean hasMetadata(String metadataKey) { return false; }
        @Override public Location getLocation() { return loc; }
        @Override public Location getEyeLocation() { return eye; }
    }
}
