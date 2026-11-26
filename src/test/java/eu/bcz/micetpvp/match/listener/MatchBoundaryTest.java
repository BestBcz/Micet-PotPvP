package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.bedfight.BedFightMatchData;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import eu.revils.revilspvp.kt.util.Cuboid;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.anyInt;
import static org.mockito.Mockito.*;

public class MatchBoundaryTest {

    private Object previousPlugin;
    private World world;
    private Cuboid bounds;
    private Location spectatorSpawn;
    private Player alice;
    private Match match;
    private MatchGeneralListener listener;

    @Before
    public void setup() throws Exception {
        Field instance = MicetPvP.class.getDeclaredField("instance");
        instance.setAccessible(true);
        previousPlugin = instance.get(null);

        world = mock(World.class);
        when(world.getName()).thenReturn("arenas");
        Block air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);

        bounds = new Cuboid(world, 0, 50, 0, 20, 80, 20);
        spectatorSpawn = new Location(world, 10.5D, 65.0D, 10.5D);

        alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(UUID.randomUUID());
        when(alice.getVelocity()).thenReturn(new Vector(0.2D, -0.35D, 0.05D));

        KitType kit = MatchFixtures.kit();
        set(kit, "id", "NODEBUFF");
        match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(alice.getUniqueId()),
                Collections.singletonList(UUID.randomUUID()));
        set(match, "state", MatchState.IN_PROGRESS);
        set(match, "spectators", new HashSet<UUID>());

        Arena arena = allocate(Arena.class);
        set(arena, "bounds", bounds);
        set(arena, "spectatorSpawn", spectatorSpawn);
        set(match, "arena", arena);

        MatchHandler matchHandler = allocate(MatchHandler.class);
        Map<UUID, Match> playing = new HashMap<>();
        playing.put(alice.getUniqueId(), match);
        set(matchHandler, "playingMatchCache", playing);
        set(matchHandler, "spectatingMatchCache", new HashMap<UUID, Match>());

        MicetPvP plugin = allocate(MicetPvP.class);
        set(plugin, "matchHandler", matchHandler);
        instance.set(null, plugin);

        listener = new MatchGeneralListener();
    }

    @After
    public void cleanup() throws Exception {
        Field instance = MicetPvP.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, previousPlugin);
    }

    @Test
    public void softHorizontalBreachPushesInwardWithoutCancellingOrFreezingGravity() {
        Location from = new Location(world, 20.8D, 64.0D, 10.5D);
        Location to = new Location(world, 21.2D, 63.7D, 10.5D);
        PlayerMoveEvent event = new PlayerMoveEvent(alice, from, to);

        listener.onPlayerMove(event);

        assertFalse("Soft boundary push must not cancel PlayerMoveEvent", event.isCancelled());
        assertEquals(to, event.getTo());

        ArgumentCaptor<Vector> velocityCaptor = ArgumentCaptor.forClass(Vector.class);
        verify(alice).setVelocity(velocityCaptor.capture());
        Vector pushed = velocityCaptor.getValue();
        assertEquals(-ArenaBoundaryPolicy.HORIZONTAL_PUSH_SPEED, pushed.getX(), 1e-6);
        assertTrue("Downward Y velocity must be preserved", pushed.getY() <= -0.35D + 1e-6);
        assertEquals(0.05D, pushed.getZ(), 1e-6);
        verify(alice, never()).teleport(any(Location.class));
    }

    @Test
    public void returningInwardInsideSoftZoneIsAllowedWithoutVelocitySpam() {
        Location from = new Location(world, 21.4D, 64.0D, 10.5D);
        Location to = new Location(world, 21.1D, 63.6D, 10.5D);

        ArenaBoundaryPolicy.Decision decision = ArenaBoundaryPolicy.resolve(
                bounds, from, to, new Vector(-0.4D, -0.3D, 0.0D), spectatorSpawn, true);

        assertEquals(ArenaBoundaryPolicy.ActionType.ALLOW, decision.getType());
    }

    @Test
    public void hardHorizontalBreachClampsOnlyViolatedAxisAndKeepsFallingY() {
        Location from = new Location(world, 21.5D, 64.0D, 10.5D);
        Location to = new Location(world, 23.0D, 63.2D, 10.5D);
        PlayerMoveEvent event = new PlayerMoveEvent(alice, from, to);

        listener.onPlayerMove(event);

        assertFalse("Hard clamp uses setTo instead of cancel-to-from", event.isCancelled());
        assertEquals(20.5D, event.getTo().getX(), 1e-6);
        assertEquals(63.2D, event.getTo().getY(), 1e-6);
        assertEquals(10.5D, event.getTo().getZ(), 1e-6);
        verify(alice).setVelocity(any(Vector.class));
    }

    @Test
    public void hardClampStepsAwayFromSolidBorderWallToPreventSuffocation() {
        Block solid = mock(Block.class);
        when(solid.getType()).thenReturn(Material.GLASS);
        when(world.getBlockAt(20, 64, 10)).thenReturn(solid);

        Location from = new Location(world, 21.5D, 64.0D, 10.5D);
        Location to = new Location(world, 23.0D, 64.0D, 10.5D);

        ArenaBoundaryPolicy.Decision decision = ArenaBoundaryPolicy.resolve(
                bounds, from, to, new Vector(0.0D, 0.0D, 0.0D), spectatorSpawn, true);

        assertEquals(ArenaBoundaryPolicy.ActionType.HARD_CLAMP, decision.getType());
        assertEquals(19.5D, decision.getClampedLocation().getX(), 1e-6);
        assertEquals(64.0D, decision.getClampedLocation().getY(), 1e-6);
    }

    @Test
    public void ceilingAllowsFallingDownAndPushesDownWhenRising() {
        Location fallingFrom = new Location(world, 10.5D, 79.4D, 10.5D);
        Location fallingTo = new Location(world, 10.5D, 79.1D, 10.5D);
        ArenaBoundaryPolicy.Decision fallingDecision = ArenaBoundaryPolicy.resolve(
                bounds, fallingFrom, fallingTo, new Vector(0.0D, -0.2D, 0.0D), spectatorSpawn, true);
        assertEquals(ArenaBoundaryPolicy.ActionType.ALLOW, fallingDecision.getType());

        Location risingFrom = new Location(world, 10.5D, 78.8D, 10.5D);
        Location risingTo = new Location(world, 10.5D, 79.2D, 10.5D);
        ArenaBoundaryPolicy.Decision risingDecision = ArenaBoundaryPolicy.resolve(
                bounds, risingFrom, risingTo, new Vector(0.0D, 0.42D, 0.0D), spectatorSpawn, true);
        assertEquals(ArenaBoundaryPolicy.ActionType.SOFT_PUSH, risingDecision.getType());
        assertTrue(risingDecision.getVelocity().getY() <= ArenaBoundaryPolicy.CEILING_PUSH_DOWN_SPEED + 1e-6);
    }

    @Test
    public void fallingIntoVoidStillTeleportsBackToSpectatorSpawn() {
        Location from = new Location(world, 10.5D, 50.0D, 10.5D);
        Location to = new Location(world, 10.5D, 49.0D, 10.5D);
        PlayerMoveEvent event = new PlayerMoveEvent(alice, from, to);

        listener.onPlayerMove(event);

        verify(alice).teleport(spectatorSpawn);
        assertFalse(event.isCancelled());
    }

    @Test
    public void enderPearlOutsideBoundsRemainsCancelled() {
        Location from = new Location(world, 19.5D, 64.0D, 10.5D);
        Location to = new Location(world, 21.5D, 64.0D, 10.5D);
        PlayerTeleportEvent event = new PlayerTeleportEvent(alice, from, to,
                PlayerTeleportEvent.TeleportCause.ENDER_PEARL);

        listener.onPlayerTeleport(event);

        assertTrue("Out-of-bounds enderpearl teleport must be cancelled", event.isCancelled());
        verify(alice, never()).setVelocity(any(Vector.class));
    }

    @Test
    public void bedFightHorizontalBreachUsesSoftPushInsteadOfAirCancel() throws Exception {
        BedFightMatchData bedFight = allocate(BedFightMatchData.class);
        set(bedFight, "match", match);
        Map<MatchTeam, Location> spawns = new IdentityHashMap<>();
        spawns.put(match.getTeams().get(0), new Location(world, 10.5D, 50.0D, 10.5D));
        set(bedFight, "teamSpawns", spawns);
        set(match, "bedFightData", bedFight);

        Location from = new Location(world, 20.8D, 64.0D, 10.5D);
        Location to = new Location(world, 21.2D, 63.5D, 10.5D);
        PlayerMoveEvent event = new PlayerMoveEvent(alice, from, to);

        listener.onPlayerMove(event);

        assertFalse("BedFight horizontal breach must not cancel mid-air", event.isCancelled());
        verify(alice).setVelocity(any(Vector.class));
    }
}
