package eu.bcz.micetpvp.arena.listener;

import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.arena.event.ArenaReleasedEvent;
import eu.revils.revilspvp.kt.util.Cuboid;

import eu.bcz.micetpvp.emeraldrush.EmeraldRushMatchData;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.HashSet;
import java.util.Set;

/**
 * Remove dropped items when {@link Arena}s are released.
 */
public final class ArenaItemResetListener implements Listener {

    @EventHandler
    public void onArenaReleased(ArenaReleasedEvent event) {
        Set<Chunk> coveredChunks = new HashSet<>();
        Cuboid bounds = event.getArena().getBounds();

        Location minPoint = bounds.getLowerNE();
        Location maxPoint = bounds.getUpperSW();
        World world = minPoint.getWorld();

        // definitely a better way to increment than += 1 but arenas
        // are small enough this doesn't matter
        for (int x = minPoint.getBlockX(); x <= maxPoint.getBlockX(); x++) {
            for (int z = minPoint.getBlockZ(); z <= maxPoint.getBlockZ(); z++) {
                // getChunkAt wants chunk x/z coords, not block coords
                coveredChunks.add(world.getChunkAt(x >> 4, z >> 4));
            }
        }

        // force load all chunks (can't iterate entities in an unload chunk)
        // that are at all covered by this map.
        coveredChunks.forEach(Chunk::load);
        coveredChunks.forEach(chunk -> {
            for (Entity entity : chunk.getEntities()) {
                // if we remove all entities we might call .remove()
                // on a player (breaks a lot of things)
                if (shouldRemoveEntity(entity) && bounds.contains(entity)) {
                    entity.remove();
                }
            }
        });
    }

    private boolean shouldRemoveEntity(Entity entity) {
        if (entity instanceof Item
                || entity instanceof TNTPrimed
                || entity instanceof Fireball
                || entity instanceof Egg
                || entity instanceof Snowball
                || entity instanceof Arrow) {
            return true;
        }
        return entity instanceof Villager && entity.hasMetadata(EmeraldRushMatchData.SHOP_VILLAGER_META);
    }

}