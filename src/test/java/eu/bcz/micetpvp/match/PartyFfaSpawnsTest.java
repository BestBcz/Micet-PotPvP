package eu.bcz.micetpvp.match;

import org.bukkit.*;
import org.bukkit.block.*;
import org.junit.Test;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import static org.junit.Assert.*;

public class PartyFfaSpawnsTest {
    private World flatWorld() {
        return world(false);
    }

    // Bukkit World and Block are interfaces. Standard proxies avoid the old
    // Mockito/CGLIB reflective class-loader access rejected by modern JDKs.
    private World world(boolean obstructed) {
        return stub(World.class, (proxy, method, args) -> {
            if (method.getName().equals("getMaxHeight")) return 256;
            if (method.getName().equals("getBlockAt") && args.length == 3)
                return block((Integer) args[1], obstructed);
            throw new AssertionError("Unexpected World call: " + method);
        });
    }

    private Block block(int y, boolean obstructed) {
        return stub(Block.class, (proxy, method, args) -> {
            if (method.getName().equals("getType"))
                return obstructed || y < 64 ? Material.STONE : Material.AIR;
            if (method.getName().equals("getRelative") && args.length == 1)
                return block(y + ((BlockFace) args[0]).getModY(), obstructed);
            throw new AssertionError("Unexpected Block call: " + method);
        });
    }

    private <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        if (method.getName().equals("equals")) return proxy == args[0];
                        if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                        if (method.getName().equals("toString")) return "Test " + type.getSimpleName();
                    }
                    return handler.invoke(proxy, method, args);
                }));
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
        World world = world(true);
        assertNull(PartyFfaSpawns.resolve(new Location(world, 0, 64, 0), 4));
    }
}
