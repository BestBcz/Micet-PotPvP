package eu.bcz.micetpvp.leaderboard;

import eu.bcz.micetpvp.testutil.PacketFixture;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity.InteractAction;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.elo.repository.EloRepository;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.util.ItemListener;
import net.minecraft.server.v1_8_R3.EntityPlayer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_8_R3.CraftServer;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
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

    private PacketFixture packets;
    private Object previousServer;
    private Object previousPlugin;
    private List<KitType> previousKitTypes;
    private World world;
    private MicetPvP plugin;
    private LeaderboardHologramHandler handler;
    private LeaderboardHologramHandler.ActiveBoard board;
    private KitType kitA, kitB, kitC;
    private final List<PacketWrapper<?>> emittedPackets = new ArrayList<>();

    @Before
    public void setup() throws Exception {
        packets = new PacketFixture();
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        previousServer = serverField.get(null);
        CraftServer server = allocate(CraftServer.class);
        net.minecraft.server.v1_8_R3.DedicatedServer console = allocate(net.minecraft.server.v1_8_R3.DedicatedServer.class);
        field(net.minecraft.server.v1_8_R3.MinecraftServer.class, "primaryThread").set(console, Thread.currentThread());
        field(CraftServer.class, "console").set(server, console);
        field(CraftServer.class, "playerView").set(server, Collections.emptyList());
        field(CraftServer.class, "pluginManager").set(server, mock(org.bukkit.plugin.PluginManager.class));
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
                "eu.bcz.micetpvp.util.hologram.HolographicDisplaysBridge"));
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
        packets.close();
    }

    @Test
    public void modernClientReceivesInvisibleArmorStandsAndZeroWitherSkulls() throws Exception {
        Viewer player18 = viewer(47, new Location(world, 0.5D, 68.0D, 4.5D));
        emittedPackets.clear();

        handler.syncHitboxesForPlayer(player18, false);

        assertFalse("1.8 viewer must receive hitbox spawn packets", emittedPackets.isEmpty());
        for (var packet : emittedPackets) {
            var spawn = PacketFixture.roundTrip((WrapperPlayServerSpawnLivingEntity) packet);
            assertSame(EntityTypes.ARMOR_STAND, spawn.getEntityType());
            assertTrue(spawn.getEntityId() < -1);
            assertEquals((byte) 32, meta(spawn, 0));
            assertEquals(20F, meta(spawn, 6));
            assertNull(meta(spawn, 10));
        }
    }

    @Test
    public void legacyClientReceivesInvisibleSlimesWithoutWitherSkulls() throws Exception {
        Viewer player17 = viewer(5, new Location(world, 0.5D, 68.0D, 4.5D));
        emittedPackets.clear();

        handler.syncHitboxesForPlayer(player17, false);

        assertEquals("3 stacked Slimes cover the 3.22-block board height", 3, emittedPackets.size());
        List<Integer> ids = new ArrayList<>();
        for (var packet : emittedPackets) {
            var spawn = PacketFixture.roundTrip((WrapperPlayServerSpawnLivingEntity) packet);
            assertSame(EntityTypes.SLIME, spawn.getEntityType());
            assertTrue(spawn.getEntityId() < -1);
            assertEquals((byte) 32, meta(spawn, 0));
            assertEquals((byte) 2, meta(spawn, 16));
            ids.add(spawn.getEntityId());
        }

        // Moving out of despawn range destroys the exact spawned IDs cleanly.
        emittedPackets.clear();
        player17.loc = new Location(world, 100.0D, 68.0D, 100.0D);
        handler.syncHitboxesForPlayer(player17, false);
        assertEquals(1, emittedPackets.size());
        assertArrayEquals(ids.stream().mapToInt(Integer::intValue).toArray(),
                ((WrapperPlayServerDestroyEntities) emittedPackets.get(0)).getEntityIds());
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

        // 1.8 right-click sends INTERACT_AT followed immediately by INTERACT
        assertTrue(handler.handleUseEntityPacket(player, targetId, InteractAction.INTERACT_AT));
        assertEquals("Right-click advances to NEXT kit", kitB, board.currentKitType);

        // Immediate companion INTERACT packet must be deduplicated (still cancelled, no double flip)
        assertTrue(handler.handleUseEntityPacket(player, targetId, InteractAction.INTERACT));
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

        assertTrue(handler.handleUseEntityPacket(player, targetId, InteractAction.ATTACK));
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
        assertFalse(handler.handleUseEntityPacket(player, 999_999, InteractAction.ATTACK));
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

    private static Object meta(WrapperPlayServerSpawnLivingEntity packet, int index) {
        for (var item : packet.getEntityMetadata()) if (item.getIndex() == index) return item.getValue();
        return null;
    }

    private Viewer viewer(int protocolVersion, Location loc) throws Exception {
        Viewer v = allocate(Viewer.class);
        v.id = UUID.randomUUID();
        v.name = "Tester" + protocolVersion;
        v.loc = loc;
        v.eye = loc.clone().add(0.0D, 1.62D, 0.0D);
        v.handle = allocate(EntityPlayer.class);

        packets.version(v, protocolVersion);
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
