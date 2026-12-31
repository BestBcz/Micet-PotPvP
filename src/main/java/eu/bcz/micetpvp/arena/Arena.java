package eu.bcz.micetpvp.arena;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.util.Callback;
import eu.revils.revilspvp.kt.util.Cuboid;
import net.minecraft.server.v1_8_R3.Blocks;
import net.minecraft.server.v1_8_R3.ChunkSection;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Skull;
import org.bukkit.craftbukkit.v1_8_R3.CraftChunk;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.util.LongHash;

import com.google.common.base.Preconditions;
import com.google.common.collect.Maps;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import net.frozenorb.chunksnapshot.ChunkSnapshot;
import eu.bcz.micetpvp.util.AngleUtils;

/**
 * Represents a pasted instance of an {@link ArenaSchematic}.
 * See {@link eu.bcz.micetpvp.arena} for a comparision of
 * {@link Arena}s and {@link ArenaSchematic}s.
 */
public final class Arena {

    /**
     * The name of the {@link ArenaSchematic} this Arena is
     * copied from.
     *
     * @see eu.bcz.micetpvp.arena
     */
    @Getter
    private String schematic;

    /**
     * What number copy this arena is.
     *
     * @see eu.bcz.micetpvp.arena
     */
    @Getter
    private int copy;

    /**
     * Bounding box for this arena
     */
    private Cuboid bounds;

    /**
     * Team 1 spawn location for this arena
     * For purposes of arena definition we ignore
     * non-two-teamed matches.
     */
    private Location team1Spawn;

    /**
     * Team 2 spawn location for this arena
     * For purposes of arena definition we ignore
     * non-two-teamed matches.
     */
    private Location team2Spawn;

    /**
     * Spectator spawn location for this arena
     */
    private Location spectatorSpawn;

    private List<Location> eventSpawns;

    /**
     * If this arena is currently being used
     *
     * @see ArenaHandler#allocateUnusedArena(Predicate)
     * @see ArenaHandler#releaseArena(Arena)
     */
    // AccessLevel.NONE so arenas can only marked as in use
    // or not in use by the appropriate methods in ArenaHandler
    @Getter
    @Setter(AccessLevel.PACKAGE)
    private transient boolean inUse;

    private final transient Map<Long, ChunkSnapshot> chunkSnapshots = Maps.newHashMap();

    public Arena() {
    } // for gson

    public Arena(String schematic, int copy, Cuboid bounds) {
        this.schematic = Preconditions.checkNotNull(schematic);
        this.copy = copy;
        this.bounds = Preconditions.checkNotNull(bounds);

        scanLocations();
    }

    public Location getSpectatorSpawn() {
        // if it's been defined in the actual map file or calculated before
        if (spectatorSpawn != null) {
            return spectatorSpawn;
        }

        int xDiff = Math.abs(team1Spawn.getBlockX() - team2Spawn.getBlockX());
        int yDiff = Math.abs(team1Spawn.getBlockY() - team2Spawn.getBlockY());
        int zDiff = Math.abs(team1Spawn.getBlockZ() - team2Spawn.getBlockZ());

        int newX = Math.min(team1Spawn.getBlockX(), team2Spawn.getBlockX()) + (xDiff / 2);
        int newY = Math.min(team1Spawn.getBlockY(), team2Spawn.getBlockY()) + (yDiff / 2);
        int newZ = Math.min(team1Spawn.getBlockZ(), team2Spawn.getBlockZ()) + (zDiff / 2);

        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        spectatorSpawn = new Location(arenaHandler.getArenaWorld(), newX, newY, newZ);

        while (spectatorSpawn.getBlock().getType().isSolid()) {
            spectatorSpawn = spectatorSpawn.add(0, 1, 0);
        }

        return spectatorSpawn;
    }

    private void scanLocations() {
        World world = bounds.getWorld();
        if (world instanceof CraftWorld) {
            for (Block skullBlock : findSkullBlocksFast((CraftWorld) world)) {
                processSkullBlock(skullBlock);
            }
        } else {
            // iterating the cuboid doesn't work because
            // its iterator is broken :(
            forEachBlock(block -> {
                if (block.getType() == Material.SKULL) {
                    processSkullBlock(block);
                }
            });
        }

        Preconditions.checkNotNull(team1Spawn, "Team 1 spawn (player skull) cannot be null.");
        Preconditions.checkNotNull(team2Spawn, "Team 2 spawn (player skull) cannot be null.");
    }

    private List<Block> findSkullBlocksFast(CraftWorld world) {
        Location start = bounds.getLowerNE();
        Location end = bounds.getUpperSW();

        int minX = start.getBlockX();
        int maxX = end.getBlockX() - 1;
        int minY = Math.max(0, start.getBlockY());
        int maxY = Math.min(world.getMaxHeight() - 1, end.getBlockY() - 1);
        int minZ = start.getBlockZ();
        int maxZ = end.getBlockZ() - 1;

        List<Block> skullBlocks = new ArrayList<>();
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            return skullBlocks;
        }

        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        int minSection = minY >> 4;
        int maxSection = maxY >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            int chunkMinX = cx << 4;
            int startLocalX = Math.max(0, minX - chunkMinX);
            int endLocalX = Math.min(15, maxX - chunkMinX);

            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                int chunkMinZ = cz << 4;
                int startLocalZ = Math.max(0, minZ - chunkMinZ);
                int endLocalZ = Math.min(15, maxZ - chunkMinZ);

                Chunk bukkitChunk = world.getChunkAt(cx, cz);
                ChunkSection[] sections = ((CraftChunk) bukkitChunk).getHandle().getSections();

                for (int sy = minSection; sy <= maxSection; sy++) {
                    ChunkSection section = sections[sy];
                    if (section == null || section.a()) {
                        continue;
                    }

                    int sectionMinY = sy << 4;
                    int startY = Math.max(minY, sectionMinY);
                    int endY = Math.min(maxY, sectionMinY + 15);
                    char[] blockIds = section.getIdArray();

                    for (int y = startY; y <= endY; y++) {
                        int ly = y & 15;
                        int yOffset = ly << 8;
                        for (int lz = startLocalZ; lz <= endLocalZ; lz++) {
                            int yzOffset = yOffset | (lz << 4);
                            for (int lx = startLocalX; lx <= endLocalX; lx++) {
                                if (blockIds[yzOffset | lx] != 0 && section.b(lx, ly, lz) == Blocks.SKULL) {
                                    skullBlocks.add(bukkitChunk.getBlock(lx, y, lz));
                                }
                            }
                        }
                    }
                }
            }
        }

        // Preserve the exact (x, y, z) traversal order used by forEachBlock so
        // team1Spawn / team2Spawn assignment remains deterministic.
        skullBlocks.sort(Comparator.comparingInt(Block::getX)
                .thenComparingInt(Block::getY)
                .thenComparingInt(Block::getZ));
        return skullBlocks;
    }

    private void processSkullBlock(Block block) {
        Skull skull = (Skull) block.getState();
        Block below = block.getRelative(BlockFace.DOWN);

        Location skullLocation = block.getLocation().clone().add(0.5, 1.5, 0.5);
        skullLocation.setYaw(AngleUtils.faceToYaw(skull.getRotation()) + 90);

        switch (skull.getSkullType()) {
            case SKELETON:
                spectatorSpawn = skullLocation;

                block.setType(Material.AIR);

                if (below.getType() == Material.FENCE) {
                    below.setType(Material.AIR);
                }

                break;
            case PLAYER:
                if (team1Spawn == null) {
                    team1Spawn = skullLocation;
                } else {
                    team2Spawn = skullLocation;
                }

                block.setType(Material.AIR);

                if (below.getType() == Material.FENCE) {
                    below.setType(Material.AIR);
                }

                break;
            case CREEPER:
                block.setType(Material.AIR);

                if (below.getType() == Material.FENCE) {
                    below.setType(Material.AIR);
                }

                if (eventSpawns == null) {
                    eventSpawns = new ArrayList<>();
                }

                if (!(eventSpawns.contains(skullLocation))) {
                    eventSpawns.add(skullLocation);
                }
            default:
                break;
        }
    }

    private void forEachBlock(Callback<Block> callback) {
        Location start = bounds.getLowerNE();
        Location end = bounds.getUpperSW();
        World world = bounds.getWorld();

        for (int x = start.getBlockX(); x < end.getBlockX(); x++) {
            for (int y = start.getBlockY(); y < end.getBlockY(); y++) {
                for (int z = start.getBlockZ(); z < end.getBlockZ(); z++) {
                    callback.callback(world.getBlockAt(x, y, z));
                }
            }
        }
    }

    public void takeSnapshot() {
        synchronized (chunkSnapshots) {
            forEachChunk(chunk -> chunkSnapshots.put(LongHash.toLong(chunk.getX(), chunk.getZ()), chunk.takeSnapshot()));
        }
    }

    public void restore() {
        synchronized (chunkSnapshots) {
            World world = bounds.getWorld();
            chunkSnapshots.entrySet().forEach(entry -> world.getChunkAt(LongHash.msw(entry.getKey()), LongHash.lsw(entry.getKey())).restoreSnapshot(entry.getValue()));
            chunkSnapshots.clear();
        }
    }

    private void forEachChunk(Callback<Chunk> callback) {
        int lowerX = bounds.getLowerX() >> 4;
        int lowerZ = bounds.getLowerZ() >> 4;
        int upperX = bounds.getUpperX() >> 4;
        int upperZ = bounds.getUpperZ() >> 4;

        World world = bounds.getWorld();

        for (int x = lowerX; x <= upperX; x++) {
            for (int z = lowerZ; z <= upperZ; z++) {
                callback.callback(world.getChunkAt(x, z));
            }
        }
    }

    @Override
    public boolean equals(Object o) {
        if (o instanceof Arena) {
            Arena a = (Arena) o;
            return a.schematic.equals(schematic) && a.copy == copy;
        } else {
            return false;
        }
    }

    @Override
    public int hashCode() {
        return Objects.hash(schematic, copy);
    }

    public Location getTeam1Spawn() {
        return team1Spawn;
    }

    public Location getTeam2Spawn() {
        return team2Spawn;
    }

    public List<Location> getEventSpawns() {
        return eventSpawns;
    }

    public Cuboid getBounds() {
        return bounds;
    }
}