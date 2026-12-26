package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.emeraldrush.EmeraldRushListener;
import eu.bcz.micetpvp.emeraldrush.EmeraldRushMatchData;
import eu.bcz.micetpvp.fireballfight.FireballFightListener;
import eu.bcz.micetpvp.fireballfight.FireballFightMatchData;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.skywars.SkyWarsListener;
import eu.bcz.micetpvp.skywars.SkyWarsMatchData;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.util.Cuboid;
import net.frozenorb.PlayerMap;
import net.minecraft.server.v1_7_R4.*;
import net.minecraft.util.io.netty.buffer.Unpooled;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BlockVector;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.spigotmc.SpigotWorldConfig;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FireballFlightTest {
    private PostMatchFixture fixture;
    private CraftPlayer player;
    private PlayerConnection connection;
    private CraftWorld world;
    private Match match;
    private final FireballLookSync sync = new FireballLookSync();
    private final List<Location> shots = new ArrayList<>();

    @Before
    public void setup() throws Exception {
        fixture = new PostMatchFixture();
        player = (CraftPlayer) fixture.player("Shooter", 0);
        player.getInventory().setItem(0, new ItemStack(Material.FIREBALL, 2));
        world = mock(CraftWorld.class);
        when(world.getName()).thenReturn("arena");
        when(player.getWorld()).thenReturn(world);
        when(player.getEyeLocation()).thenReturn(new Location(world, 2, 66, 3, 15F, 10F));
        EntityPlayer handle = allocate(EntityPlayer.class);
        handle.d(42);
        when(player.getHandle()).thenReturn(handle);
        connection = mock(PlayerConnection.class);
        when(connection.getPlayer()).thenReturn(player);
        handle.playerConnection = connection;
        match = allocate(Match.class);
        set(match, "state", MatchState.IN_PROGRESS);
        fixture.playing.put(player.getUniqueId(), match);
        Arena arena = new Arena();
        set(arena, "bounds", new Cuboid(world, -45, 0, -25, 45, 100, 25));
        set(match, "arena", arena);
    }

    @After
    public void cleanup() throws Exception {
        ExplosiveCombatHelper.clearMatch(match);
        if (fixture != null) fixture.close();
    }

    @Test
    public void firstMovementSuppliesAimOnlyOnceAtOriginalEyePosition() {
        sync.queue(player, shots::add);
        sync.queue(player, shots::add);
        when(player.getEyeLocation()).thenReturn(new Location(world, 10, 70, 8));
        fixture.ticks.advance(1); // Scheduler heartbeat in the click tick.
        assertTrue(shots.isEmpty());
        sync.handleReceivedPacket(connection, look(450F, -32F));
        sync.handleReceivedPacket(connection, look(0F, 0F));
        fixture.ticks.advance(2);
        assertEquals(1, shots.size());
        assertEquals(new Location(world, 2, 66, 3, 90F, -32F), shots.get(0));
    }

    @Test
    public void noLookUsesClickRotationAndTimeoutUsesLastFiniteClientRotation() {
        connection.lastClientYaw = -45F;
        connection.lastClientPitch = 105F;
        sync.queue(player, shots::add);
        sync.handleReceivedPacket(connection, new PacketPlayInFlying());
        sync.queue(player, shots::add);
        sync.handleReceivedPacket(connection, look(Float.NaN, -60F));
        sync.queue(player, shots::add);
        fixture.ticks.advance(2);
        assertEquals(3, shots.size());
        assertEquals(player.getEyeLocation(), shots.get(0));
        assertEquals(player.getEyeLocation(), shots.get(1));
        assertEquals(new Location(world, 2, 66, 3, -45F, 90F), shots.get(2));
    }

    @Test
    public void cancelledOrChangedHandNeverReleasesPendingShot() {
        sync.queue(player, shots::add);
        sync.cancel(player);
        sync.handleReceivedPacket(connection, look(10F, 0F));
        sync.queue(player, shots::add);
        player.getInventory().setItem(1, player.getItemInHand().clone());
        player.getInventory().setHeldItemSlot(1);
        sync.handleReceivedPacket(connection, look(20F, 0F));
        sync.queue(player, shots::add);
        player.getItemInHand().setAmount(1);
        fixture.ticks.advance(3);
        assertTrue(shots.isEmpty());
    }

    @Test
    public void fireballFightUsesNextLookAndTracksFlightOnBothProtocols() throws Exception {
        FireballFightMatchData data = allocate(FireballFightMatchData.class);
        set(data, "fireballCooldowns", new HashMap<>());
        set(match, "fireballFightData", data);
        assertSynchronizedFlight(new FireballFightListener(sync)::onFireballRightClick);
        assertTrue(data.getFireballCooldowns().containsKey(player.getUniqueId()));
    }

    @Test
    public void emeraldRushUsesNextLookAndTracksFlightOnBothProtocols() throws Exception {
        EmeraldRushMatchData data = allocate(EmeraldRushMatchData.class);
        set(data, "fireballCooldowns", new HashMap<>());
        set(match, "emeraldRushData", data);
        assertSynchronizedFlight(new EmeraldRushListener(sync)::onInteract);
        assertTrue(data.getFireballCooldowns().containsKey(player.getUniqueId()));
    }

    @Test
    public void emeraldDepositTakesPrecedenceOverFiring() throws Exception {
        MatchTeam team = new MatchTeam(player.getUniqueId());
        set(match, "teams", Collections.singletonList(team));
        EmeraldRushMatchData data = allocate(EmeraldRushMatchData.class);
        set(match, "emeraldRushData", data);
        set(data, "match", match);
        set(data, "lifeBlockOwners", Collections.singletonMap(new BlockVector(0, 0, 0), team));
        set(data, "teamLives", new HashMap<>(Collections.singletonMap(team, 2)));
        set(data, "lifeBlockHolograms", Collections.emptyMap());
        set(data, "fireballCooldowns", new HashMap<>());
        player.getInventory().setItem(1, new ItemStack(Material.EMERALD, 3));
        PlayerInteractEvent click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                player.getItemInHand(), mock(Block.class), BlockFace.UP);
        new EmeraldRushListener(sync).onInteract(click);
        sync.handleReceivedPacket(connection, look(90F, 0F));
        assertTrue(click.isCancelled());
        assertEquals(5, data.getLives(team));
        assertTrue(data.getFireballCooldowns().isEmpty());
        assertEquals(2, player.getItemInHand().getAmount());
        verify(world, never()).getHandle();
    }

    @SuppressWarnings("unchecked")
    private void assertSynchronizedFlight(Consumer<PlayerInteractEvent> interact) throws Exception {
        WorldServer server = mock(WorldServer.class);
        when(world.getHandle()).thenReturn(server);
        when(server.getWorld()).thenReturn(world);
        server.worldProvider = mock(WorldProvider.class);
        setWorldField(server, "spigotConfig", allocate(SpigotWorldConfig.class));
        setWorldField(server, "playerMap", new PlayerMap());
        server.tracker = new EntityTracker(server);
        List<EntityTrackerEntry> entries = new ArrayList<>();
        when(server.addEntity(any(EntityLargeFireball.class), eq(SpawnReason.CUSTOM))).thenAnswer(call -> {
            EntityLargeFireball ball = (EntityLargeFireball) call.getArguments()[0];
            assertEquals(1.2D, ball.locX, 1e-6);
            assertEquals(-1.5D, ball.motX, 1e-6);
            EntityTrackerEntry entry = new EntityTrackerEntry(server.tracker, ball, 64, 10, false);
            server.tracker.trackedEntities.a(ball.getId(), entry);
            entry.trackedPlayers.add(player.getHandle());
            entries.add(entry);
            Method spawn = EntityTrackerEntry.class.getDeclaredMethod("c");
            spawn.setAccessible(true);
            for (int version : new int[]{5, 47}) {
                PacketDataSerializer data = new PacketDataSerializer(Unpooled.buffer(), version);
                ((PacketPlayOutSpawnEntity) spawn.invoke(entry)).b(data);
                assertEquals(ball.getId(), data.a());
                assertEquals(63, data.readByte());
                data.skipBytes(14); // XYZ, pitch and yaw.
                assertEquals(42, data.readInt());
                assertTrue(data.readShort() < 0);
                assertEquals(0, data.readShort());
                assertEquals(0, data.readShort());
                data.release();
            }
            return true;
        });

        PlayerInteractEvent click = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR,
                player.getItemInHand(), null, BlockFace.SELF);
        interact.accept(click);
        assertEquals(Event.Result.DENY, click.useItemInHand());
        assertTrue(entries.isEmpty());
        assertEquals(2, player.getItemInHand().getAmount());
        sync.handleReceivedPacket(connection, look(90F, 0F));
        assertEquals(1, entries.size());
        assertEquals(1, player.getItemInHand().getAmount());
        assertEquals(91, entries.get(0).getRange());
        verify(connection).sendPacket(any(PacketPlayOutEntityVelocity.class));
        fixture.ticks.advance(20);
        verify(connection, times(11)).sendPacket(any(PacketPlayOutEntityVelocity.class));
    }

    @Test
    public void fireballFightCentersTntAndRaisesCountdown() throws Exception {
        FireballFightMatchData data = allocate(FireballFightMatchData.class);
        set(match, "fireballFightData", data);
        set(data, "holograms", new MatchHologramHelper());
        assertTntPlacement(new FireballFightListener(sync)::onTntPlace, 70);
    }

    @Test
    public void emeraldRushCentersTntAndRaisesCountdown() throws Exception {
        EmeraldRushMatchData data = allocate(EmeraldRushMatchData.class);
        set(match, "emeraldRushData", data);
        set(data, "holograms", new MatchHologramHelper());
        assertTntPlacement(new EmeraldRushListener(sync)::onTntPlace, 70);
    }

    @Test
    public void skyWarsCentersTntAndRaisesCountdownWithItsOwnFuse() throws Exception {
        SkyWarsMatchData data = allocate(SkyWarsMatchData.class);
        set(match, "skyWarsData", data);
        set(data, "holograms", new MatchHologramHelper());
        assertTntPlacement(new SkyWarsListener()::onTntPlace, 40);
    }

    private void assertTntPlacement(Consumer<BlockPlaceEvent> place, int fuseTicks) throws Exception {
        set(match, "placedBlocks", new HashSet<>());
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(Material.TNT);
        when(block.getLocation()).thenReturn(new Location(world, 4, 64, -3));
        BlockPlaceEvent event = mock(BlockPlaceEvent.class);
        when(event.getBlockPlaced()).thenReturn(block);
        when(event.getPlayer()).thenReturn(player);
        TNTPrimed tnt = mock(TNTPrimed.class);
        when(tnt.getUniqueId()).thenReturn(UUID.randomUUID());
        when(world.spawn(new Location(world, 4.5, 64.5, -2.5), TNTPrimed.class)).thenReturn(tnt);
        // Capture the locations handed to the optional hologram bridge, with no display plugin loaded.
        Location position = mock(Location.class);
        Location initial = new Location(null, 4.5, 64.5, -2.5);
        Location rising = new Location(null, 4.5, 64.66, -2.5);
        when(tnt.getLocation()).thenReturn(position);
        when(position.clone()).thenReturn(initial, rising);
        place.accept(event);
        assertTrue(ExplosiveCombatHelper.isTracked(tnt));
        verify(block).setType(Material.AIR);
        verify(tnt).setFuseTicks(fuseTicks);
        assertEquals(66.70, initial.getY(), 1e-6);
        fixture.ticks.advance(2);
        assertEquals(66.86, rising.getY(), 1e-6);
    }

    private static PacketPlayInFlying look(float yaw, float pitch) {
        PacketPlayInFlying packet = mock(PacketPlayInFlying.class);
        when(packet.k()).thenReturn(true);
        when(packet.g()).thenReturn(yaw);
        when(packet.h()).thenReturn(pitch);
        return packet;
    }

    private static void setWorldField(WorldServer world, String name, Object value) throws Exception {
        Field field = World.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(world, value);
    }
}
