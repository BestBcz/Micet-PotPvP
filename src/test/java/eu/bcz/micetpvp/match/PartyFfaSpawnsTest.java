package eu.bcz.micetpvp.match;

import org.bukkit.*;
import org.bukkit.block.*;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.mockito.Matchers.*;

public class PartyFfaSpawnsTest {
    private World flatWorld() {
        World world = mock(World.class);
        when(world.getMaxHeight()).thenReturn(256);
        Block air = mock(Block.class), ground = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        when(ground.getType()).thenReturn(Material.STONE);
        when(air.getRelative(BlockFace.UP)).thenReturn(air);
        when(air.getRelative(BlockFace.DOWN)).thenReturn(ground);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        return world;
    }

    @Test public void twoPlayersAreOpposedAndFaceCenter() {
        Location center = new Location(flatWorld(), 10.5, 64, 20.5);
        List<Location> spawns = PartyFfaSpawns.resolve(center, 2);
        assertEquals(2, spawns.size());
        assertEquals(4, spawns.get(0).distance(spawns.get(1)), 0.0001);
        for (Location spawn : spawns) {
            assertEquals(2, spawn.distance(center), 0.0001);
            assertEquals(1, spawn.getDirection().dot(center.toVector().subtract(spawn.toVector()).normalize()), 0.0001);
        }
    }

    @Test public void manyTeamsKeepTheirCircularOrder() {
        Location center = new Location(flatWorld(), 0.5, 64, 0.5);
        List<Location> spawns = PartyFfaSpawns.resolve(center, 32);
        assertEquals(32, spawns.size());
        for (int i = 0; i < 32; i++) {
            assertEquals(center.getX() + Math.cos(2 * Math.PI * i / 32) * 2, spawns.get(i).getX(), 0.0001);
            assertEquals(2, center.distance(spawns.get(i)), 0.0001);
        }
    }

    @Test public void unsafeGroundFailsInsteadOfUsingTeamTwoSpawn() {
        World world = flatWorld();
        Block solid = mock(Block.class);
        when(solid.getType()).thenReturn(Material.STONE);
        when(solid.getRelative(BlockFace.DOWN)).thenReturn(solid);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(solid);
        assertNull(PartyFfaSpawns.resolve(new Location(world, 0, 64, 0), 4));
    }
}
