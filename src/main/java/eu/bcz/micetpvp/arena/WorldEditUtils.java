package eu.bcz.micetpvp.arena;

import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.EditSessionFactory;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.blocks.BlockType;
import com.sk89q.worldedit.bukkit.BukkitWorld;
import com.sk89q.worldedit.schematic.SchematicFormat;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.util.Cuboid;

import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;

import java.io.File;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class WorldEditUtils {

    private static com.sk89q.worldedit.world.World worldEditWorld;

    public static void primeWorldEditApi() {
        if (worldEditWorld != null) {
            return;
        }

        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        worldEditWorld = new BukkitWorld(arenaHandler.getArenaWorld());
    }

    private static EditSession newEditSession(boolean fastMode) {
        primeWorldEditApi();

        EditSessionFactory esFactory = WorldEdit.getInstance().getEditSessionFactory();
        EditSession session = esFactory.getEditSession(worldEditWorld, Integer.MAX_VALUE);
        if (fastMode) {
            session.setFastMode(true);
        }
        return session;
    }

    public static CuboidClipboard loadSchematic(ArenaSchematic schematic) throws Exception {
        return SchematicFormat.MCEDIT.load(schematic.getSchematicFile());
    }

    public static CuboidClipboard paste(ArenaSchematic schematic, Vector pasteAt) throws Exception {
        CuboidClipboard clipboard = loadSchematic(schematic);
        return paste(clipboard, pasteAt);
    }

    public static CuboidClipboard paste(CuboidClipboard clipboard, Vector pasteAt) throws Exception {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        World arenaWorld = arenaHandler.getArenaWorld();
        if (arenaWorld instanceof CraftWorld) {
            FastArenaPaster.paste((CraftWorld) arenaWorld, clipboard, pasteAt);
            return clipboard;
        }

        EditSession session = newEditSession(true);
        pasteClipboard(clipboard, session, pasteAt);
        return clipboard;
    }

    static void pasteClipboard(CuboidClipboard clipboard, EditSession session, Vector pasteAt)
            throws MaxChangedBlocksException {
        // systems like the ArenaGrid assume that pastes will 'begin' directly at the Vector
        // provided. to ensure we can do this, we manually clear any offset (distance from
        // corner of schematic to player) to ensure our pastes aren't dependant on the
        // location of the player when copied
        clipboard.setOffset(new Vector(0, 0, 0));

        // Suppress block physics during block-by-block pastes so multi-block and attached
        // structures (such as beds enclosed by defence blocks) cannot break and drop
        // before adjacent blocks finish pasting.
        session.setFastMode(true);
        try {
            clipboard.paste(session, pasteAt, true);
        } finally {
            session.flushQueue();
        }
    }

    public static void save(ArenaSchematic schematic, Vector saveFrom) throws Exception {
        EditSession session = newEditSession(false);

        Vector schematicSize = readSchematicSize(schematic);

        CuboidClipboard newSchematic = new CuboidClipboard(schematicSize, saveFrom);
        newSchematic.copy(session);

        SchematicFormat.MCEDIT.save(newSchematic, schematic.getSchematicFile());
    }

    public static void clear(Cuboid bounds) {
        clear(
            new Vector(bounds.getLowerX(), bounds.getLowerY(), bounds.getLowerZ()),
            new Vector(bounds.getUpperX(), bounds.getUpperY(), bounds.getUpperZ())
        );
    }

    public static void clear(Vector lower, Vector upper) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        clearWorldRegion(arenaHandler.getArenaWorld(), lower, upper);
    }

    static void clearWorldRegion(World world, Vector lower, Vector upper) {
        if (world instanceof CraftWorld) {
            FastArenaPaster.clearRegion((CraftWorld) world, lower, upper);
            return;
        }

        int minX = Math.min(lower.getBlockX(), upper.getBlockX());
        int maxX = Math.max(lower.getBlockX(), upper.getBlockX());
        int minY = Math.max(0, Math.min(lower.getBlockY(), upper.getBlockY()));
        int maxY = Math.min(world.getMaxHeight() - 1, Math.max(lower.getBlockY(), upper.getBlockY()));
        int minZ = Math.min(lower.getBlockZ(), upper.getBlockZ());
        int maxZ = Math.max(lower.getBlockZ(), upper.getBlockZ());

        if (minY > maxY) {
            return;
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
                boolean wasLoaded = world.isChunkLoaded(cx, cz);
                if (!wasLoaded && !world.loadChunk(cx, cz, false)) {
                    continue;
                }

                Chunk chunk = world.getChunkAt(cx, cz);
                ChunkSnapshot snapshot = chunk.getChunkSnapshot(false, false, false);

                int chunkMinZ = cz << 4;
                int startLocalZ = Math.max(0, minZ - chunkMinZ);
                int endLocalZ = Math.min(15, maxZ - chunkMinZ);
                boolean modified = false;

                for (int sy = minSection; sy <= maxSection; sy++) {
                    if (snapshot.isSectionEmpty(sy)) {
                        continue;
                    }

                    int startY = Math.max(minY, sy << 4);
                    int endY = Math.min(maxY, (sy << 4) + 15);

                    for (int lx = startLocalX; lx <= endLocalX; lx++) {
                        for (int lz = startLocalZ; lz <= endLocalZ; lz++) {
                            for (int y = startY; y <= endY; y++) {
                                int typeId = snapshot.getBlockTypeId(lx, y, lz);
                                if (typeId == 0) {
                                    continue;
                                }

                                Block block = chunk.getBlock(lx, y, lz);
                                if (BlockType.isContainerBlock(typeId)) {
                                    BlockState state = block.getState();
                                    if (state instanceof InventoryHolder) {
                                        ((InventoryHolder) state).getInventory().clear();
                                    }
                                }

                                block.setTypeIdAndData(0, (byte) 0, false);
                                modified = true;
                            }
                        }
                    }
                }

                for (Entity entity : chunk.getEntities()) {
                    if (entity instanceof Player) {
                        continue;
                    }

                    Location loc = entity.getLocation();
                    int ex = loc.getBlockX();
                    int ey = loc.getBlockY();
                    int ez = loc.getBlockZ();

                    if (ex >= minX && ex <= maxX && ey >= minY && ey <= maxY && ez >= minZ && ez <= maxZ) {
                        entity.remove();
                        modified = true;
                    }
                }

                if (modified) {
                    world.refreshChunk(cx, cz);
                } else if (!wasLoaded) {
                    world.unloadChunkRequest(cx, cz);
                }
            }
        }
    }

    public static Vector readSchematicSize(ArenaSchematic schematic) throws Exception {
        File schematicFile = schematic.getSchematicFile();
        CuboidClipboard clipboard = SchematicFormat.MCEDIT.load(schematicFile);

        return clipboard.getSize();
    }

    public static Location vectorToLocation(Vector vector) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();

        return new Location(
            arenaHandler.getArenaWorld(),
            vector.getBlockX(),
            vector.getBlockY(),
            vector.getBlockZ()
        );
    }

}