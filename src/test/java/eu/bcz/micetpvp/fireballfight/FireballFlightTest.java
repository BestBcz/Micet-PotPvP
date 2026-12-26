package eu.bcz.micetpvp.fireballfight;

import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper.ExplosiveProfile;
import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.util.Cuboid;
import net.frozenorb.PlayerMap;
import net.minecraft.server.v1_7_R4.*;
import net.minecraft.util.io.netty.buffer.Unpooled;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.inventory.ItemStack;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.spigotmc.SpigotWorldConfig;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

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
        set(match, "fireballFightData", allocate(FireballFightMatchData.class));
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
    @SuppressWarnings("unchecked")
    public void firstTrackerPacketAlreadyContainsShooterAndAimOnBothProtocols() throws Exception {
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

        Location aim = new Location(world, 2, 66, 3, 90F, 0F);
        assertTrue(ExplosiveCombatHelper.launchFireball(match, player, new HashMap<>(), 10,
                ExplosiveProfile.fireball(), aim));
        assertEquals(1, player.getItemInHand().getAmount());
        assertEquals(91, entries.get(0).getRange());
        verify(connection).sendPacket(any(PacketPlayOutEntityVelocity.class));
        fixture.ticks.advance(20);
        verify(connection, times(11)).sendPacket(any(PacketPlayOutEntityVelocity.class));
    }

    @Test
    public void tntSpawnsAtBlockCenterAndCountdownFollowsItsRise() {
        org.bukkit.block.Block block = mock(org.bukkit.block.Block.class);
        when(block.getLocation()).thenReturn(new Location(world, 4, 64, -3));
        TNTPrimed tnt = mock(TNTPrimed.class);
        when(tnt.getUniqueId()).thenReturn(UUID.randomUUID());
        when(world.spawn(new Location(world, 4.5, 64.5, -2.5), TNTPrimed.class)).thenReturn(tnt);
        // Capture the locations handed to the optional hologram bridge, with no display plugin loaded.
        Location position = mock(Location.class);
        Location initial = new Location(null, 4.5, 64.5, -2.5);
        Location rising = new Location(null, 4.5, 64.66, -2.5);
        when(tnt.getLocation()).thenReturn(position);
        when(position.clone()).thenReturn(initial, rising);
        assertSame(tnt, ExplosiveCombatHelper.primeTnt(match, player, block,
                ExplosiveProfile.tnt(70), new MatchHologramHelper()));
        verify(block).setType(Material.AIR);
        verify(tnt).setFuseTicks(70);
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
