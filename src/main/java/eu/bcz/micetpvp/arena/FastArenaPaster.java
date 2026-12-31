package eu.bcz.micetpvp.arena;

import com.sk89q.jnbt.ByteArrayTag;
import com.sk89q.jnbt.ByteTag;
import com.sk89q.jnbt.CompoundTag;
import com.sk89q.jnbt.DoubleTag;
import com.sk89q.jnbt.EndTag;
import com.sk89q.jnbt.FloatTag;
import com.sk89q.jnbt.IntArrayTag;
import com.sk89q.jnbt.IntTag;
import com.sk89q.jnbt.ListTag;
import com.sk89q.jnbt.LongTag;
import com.sk89q.jnbt.ShortTag;
import com.sk89q.jnbt.StringTag;
import com.sk89q.jnbt.Tag;
import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.blocks.BaseBlock;

import net.minecraft.server.v1_8_R3.Block;
import net.minecraft.server.v1_8_R3.BlockPosition;
import net.minecraft.server.v1_8_R3.Blocks;
import net.minecraft.server.v1_8_R3.Chunk;
import net.minecraft.server.v1_8_R3.ChunkSection;
import net.minecraft.server.v1_8_R3.IBlockData;
import net.minecraft.server.v1_8_R3.IContainer;
import net.minecraft.server.v1_8_R3.IInventory;
import net.minecraft.server.v1_8_R3.NBTBase;
import net.minecraft.server.v1_8_R3.NBTTagByte;
import net.minecraft.server.v1_8_R3.NBTTagByteArray;
import net.minecraft.server.v1_8_R3.NBTTagCompound;
import net.minecraft.server.v1_8_R3.NBTTagDouble;
import net.minecraft.server.v1_8_R3.NBTTagFloat;
import net.minecraft.server.v1_8_R3.NBTTagInt;
import net.minecraft.server.v1_8_R3.NBTTagIntArray;
import net.minecraft.server.v1_8_R3.NBTTagList;
import net.minecraft.server.v1_8_R3.NBTTagLong;
import net.minecraft.server.v1_8_R3.NBTTagShort;
import net.minecraft.server.v1_8_R3.NBTTagString;
import net.minecraft.server.v1_8_R3.NibbleArray;
import net.minecraft.server.v1_8_R3.TileEntity;
import net.minecraft.server.v1_8_R3.WorldServer;

import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.CraftChunk;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.util.LongHash;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Direct NMS v1_8_R3 chunk-section paster and clearer for arena schematics.
 *
 * <p>WorldEdit 6.1's {@code Spigot_v1_8_R3.setBlock} routes every pasted block through
 * {@code CraftBlock.setTypeIdAndData} -> {@code World.setTypeAndData(..., 2)} even in fast mode.
 * Pasting bottom-to-top into a void world at Y=80 triggers {@code Chunk.d} / {@code World.c}
 * 3D skylight flood-fills on every single block, freezing the server thread until the Spigot
 * watchdog kills the server. Writing directly to {@link ChunkSection}s and running a single
 * post-paste relight + chunk sync eliminates the cascade while preserving block data, physics
 * suppression (e.g. enclosed beds), TileEntity NBT, and lighting.</p>
 */
final class FastArenaPaster {

    private static final int MAX_WORLD_Y = 255;
    private static final int[][] CARDINAL_DIRECTIONS = {
        { 1, 0, 0 },
        { -1, 0, 0 },
        { 0, 1, 0 },
        { 0, -1, 0 },
        { 0, 0, 1 },
        { 0, 0, -1 }
    };
    private static final int[][] HORIZONTAL_DIRECTIONS = {
        { 1, 0 },
        { -1, 0 },
        { 0, 1 },
        { 0, -1 }
    };

    private FastArenaPaster() {
    }

    static void paste(CraftWorld craftWorld, CuboidClipboard clipboard, Vector pasteAt) {
        clipboard.setOffset(new Vector(0, 0, 0));

        int width = clipboard.getWidth();
        int height = clipboard.getHeight();
        int length = clipboard.getLength();
        if (width <= 0 || height <= 0 || length <= 0) {
            return;
        }

        int originX = pasteAt.getBlockX();
        int originY = pasteAt.getBlockY();
        int originZ = pasteAt.getBlockZ();

        int minWorldY = Math.max(0, originY);
        int maxWorldY = Math.min(MAX_WORLD_Y, originY + height - 1);
        if (minWorldY > maxWorldY) {
            return;
        }

        WorldServer nmsWorld = craftWorld.getHandle();
        pasteToWorldServer(nmsWorld, (cx, cz) -> ((CraftChunk) craftWorld.getChunkAt(cx, cz)).getHandle(),
                clipboard, originX, originY, originZ, width, height, length, minWorldY, maxWorldY);
    }

    static void pasteToWorldServer(
            WorldServer nmsWorld,
            ChunkLoader chunkLoader,
            CuboidClipboard clipboard,
            int originX,
            int originY,
            int originZ,
            int width,
            int height,
            int length,
            int minWorldY,
            int maxWorldY) {
        int maxWorldX = originX + width - 1;
        int maxWorldZ = originZ + length - 1;
        int minChunkX = originX >> 4;
        int maxChunkX = maxWorldX >> 4;
        int minChunkZ = originZ >> 4;
        int maxChunkZ = maxWorldZ >> 4;

        boolean hasSky = !nmsWorld.worldProvider.o();
        Map<Long, Chunk> modifiedChunks = new HashMap<>();

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            int chunkMinX = cx << 4;
            int startWorldX = Math.max(originX, chunkMinX);
            int endWorldX = Math.min(maxWorldX, chunkMinX + 15);

            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                int chunkMinZ = cz << 4;
                int startWorldZ = Math.max(originZ, chunkMinZ);
                int endWorldZ = Math.min(maxWorldZ, chunkMinZ + 15);

                Chunk nmsChunk = null;
                ChunkSection[] sections = null;

                for (int worldX = startWorldX; worldX <= endWorldX; worldX++) {
                    int relX = worldX - originX;
                    int localX = worldX & 15;

                    for (int worldZ = startWorldZ; worldZ <= endWorldZ; worldZ++) {
                        int relZ = worldZ - originZ;
                        int localZ = worldZ & 15;

                        for (int worldY = minWorldY; worldY <= maxWorldY; worldY++) {
                            BaseBlock baseBlock = clipboard.getBlock(new Vector(relX, worldY - originY, relZ));
                            if (baseBlock == null || baseBlock.isAir()) {
                                continue;
                            }

                            int blockId = baseBlock.getId();
                            Block nmsBlock = Block.getById(blockId);
                            if (nmsBlock == null || nmsBlock == Blocks.AIR) {
                                continue;
                            }

                            int legacyData = baseBlock.getData() & 0xF;
                            IBlockData blockData = resolveBlockData(nmsBlock, legacyData);

                            if (nmsChunk == null) {
                                nmsChunk = chunkLoader.loadChunk(cx, cz);
                                sections = nmsChunk.getSections();
                                modifiedChunks.put(LongHash.toLong(cx, cz), nmsChunk);
                            }

                            int sectionIndex = worldY >> 4;
                            ChunkSection section = sections[sectionIndex];
                            if (section == null) {
                                section = new ChunkSection(sectionIndex << 4, hasSky);
                                sections[sectionIndex] = section;
                            }

                            int localY = worldY & 15;
                            IBlockData previous = section.getType(localX, localY, localZ);
                            if (previous != null && previous.getBlock().isTileEntity()) {
                                removeTileEntity(nmsWorld, nmsChunk, new BlockPosition(worldX, worldY, worldZ));
                            }

                            section.setType(localX, localY, localZ, blockData);

                            if (nmsBlock instanceof IContainer) {
                                BlockPosition pos = new BlockPosition(worldX, worldY, worldZ);
                                TileEntity tileEntity = ((IContainer) nmsBlock).a(nmsWorld, legacyData);
                                if (tileEntity != null) {
                                    tileEntity.a(nmsWorld);
                                    tileEntity.a(pos);

                                    CompoundTag nativeTag = baseBlock.getNbtData();
                                    if (nativeTag != null) {
                                        NBTTagCompound tag = (NBTTagCompound) toNmsTag(nativeTag);
                                        if (tag != null) {
                                            tag.setInt("x", worldX);
                                            tag.setInt("y", worldY);
                                            tag.setInt("z", worldZ);
                                            tileEntity.a(tag);
                                            tileEntity.a(pos);
                                        }
                                    }

                                    tileEntity.E();
                                    nmsChunk.a(tileEntity);
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!modifiedChunks.isEmpty()) {
            relightAndSyncChunks(nmsWorld, modifiedChunks);
        }
    }

    static void clearRegion(CraftWorld craftWorld, Vector lower, Vector upper) {
        int minX = Math.min(lower.getBlockX(), upper.getBlockX());
        int maxX = Math.max(lower.getBlockX(), upper.getBlockX());
        int minY = Math.max(0, Math.min(lower.getBlockY(), upper.getBlockY()));
        int maxY = Math.min(craftWorld.getMaxHeight() - 1, Math.max(lower.getBlockY(), upper.getBlockY()));
        int minZ = Math.min(lower.getBlockZ(), upper.getBlockZ());
        int maxZ = Math.max(lower.getBlockZ(), upper.getBlockZ());

        if (minY > maxY) {
            return;
        }

        WorldServer nmsWorld = craftWorld.getHandle();
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        int minSection = minY >> 4;
        int maxSection = maxY >> 4;

        IBlockData air = Blocks.AIR.getBlockData();
        Map<Long, Chunk> modifiedChunks = new HashMap<>();

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            int chunkMinX = cx << 4;
            int startLocalX = Math.max(0, minX - chunkMinX);
            int endLocalX = Math.min(15, maxX - chunkMinX);

            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                boolean wasLoaded = craftWorld.isChunkLoaded(cx, cz);
                if (!wasLoaded && !craftWorld.loadChunk(cx, cz, false)) {
                    continue;
                }

                org.bukkit.Chunk bukkitChunk = craftWorld.getChunkAt(cx, cz);
                Chunk nmsChunk = ((CraftChunk) bukkitChunk).getHandle();
                ChunkSection[] sections = nmsChunk.getSections();

                int chunkMinZ = cz << 4;
                int startLocalZ = Math.max(0, minZ - chunkMinZ);
                int endLocalZ = Math.min(15, maxZ - chunkMinZ);
                boolean blocksModified = false;
                boolean entitiesModified = false;

                for (int sy = minSection; sy <= maxSection; sy++) {
                    ChunkSection section = sections[sy];
                    if (section == null || section.a()) {
                        continue;
                    }

                    int startY = Math.max(minY, sy << 4);
                    int endY = Math.min(maxY, (sy << 4) + 15);

                    for (int y = startY; y <= endY; y++) {
                        int ly = y & 15;
                        for (int lx = startLocalX; lx <= endLocalX; lx++) {
                            for (int lz = startLocalZ; lz <= endLocalZ; lz++) {
                                IBlockData existing = section.getType(lx, ly, lz);
                                Block existingBlock = existing.getBlock();
                                if (existingBlock == Blocks.AIR) {
                                    continue;
                                }

                                if (existingBlock.isTileEntity()) {
                                    removeTileEntity(nmsWorld, nmsChunk, new BlockPosition(chunkMinX + lx, y, chunkMinZ + lz));
                                }

                                section.setType(lx, ly, lz, air);
                                blocksModified = true;
                            }
                        }
                    }

                    if (section.a()) {
                        sections[sy] = null;
                    }
                }

                for (Entity entity : bukkitChunk.getEntities()) {
                    if (entity instanceof Player) {
                        continue;
                    }

                    Location loc = entity.getLocation();
                    int ex = loc.getBlockX();
                    int ey = loc.getBlockY();
                    int ez = loc.getBlockZ();

                    if (ex >= minX && ex <= maxX && ey >= minY && ey <= maxY && ez >= minZ && ez <= maxZ) {
                        entity.remove();
                        entitiesModified = true;
                    }
                }

                if (blocksModified) {
                    modifiedChunks.put(LongHash.toLong(cx, cz), nmsChunk);
                } else if (entitiesModified) {
                    nmsChunk.e();
                    nmsChunk.mustSave = true;
                } else if (!wasLoaded) {
                    craftWorld.unloadChunkRequest(cx, cz);
                }
            }
        }

        if (!modifiedChunks.isEmpty()) {
            relightAndSyncChunks(nmsWorld, modifiedChunks);
        }
    }

    static void relightAndSyncChunks(WorldServer nmsWorld, Map<Long, Chunk> modifiedChunks) {
        boolean hasSky = !nmsWorld.worldProvider.o();
        Map<Long, Chunk> syncChunks = new HashMap<>(modifiedChunks);

        // Step 1: Reset light arrays on modified chunks and compute heightmaps + direct vertical sky light.
        for (Chunk chunk : modifiedChunks.values()) {
            ChunkSection[] sections = chunk.getSections();
            for (ChunkSection section : sections) {
                if (section == null) {
                    continue;
                }
                NibbleArray emitted = section.getEmittedLightArray();
                if (emitted != null) {
                    Arrays.fill(emitted.a(), (byte) 0);
                }
                if (hasSky) {
                    NibbleArray sky = section.getSkyLightArray();
                    if (sky != null) {
                        Arrays.fill(sky.a(), (byte) 0);
                    }
                }
            }
            chunk.initLighting();
        }

        // Step 2: Bounded multi-source BFS for block light (torches, glowstone, lava, sea lanterns, etc.).
        LongCoordQueue queue = new LongCoordQueue();
        seedEmittedLight(nmsWorld, modifiedChunks, syncChunks, queue);
        propagateLight(nmsWorld, syncChunks, queue, false);

        // Step 3: Bounded multi-source BFS for horizontal sky light under roofs, bridges, and trees.
        if (hasSky) {
            queue.clear();
            seedSkyLight(nmsWorld, modifiedChunks, syncChunks, queue);
            propagateLight(nmsWorld, syncChunks, queue, true);
        }

        // Step 4: Mark chunks dirty for persistence and resend full chunk packets to any nearby viewers.
        for (Chunk chunk : syncChunks.values()) {
            chunk.e();
            chunk.mustSave = true;
            if (nmsWorld.getPlayerChunkMap() != null) {
                nmsWorld.getPlayerChunkMap().resendArenaChunk(chunk);
            }
        }
    }

    private static void seedEmittedLight(
            WorldServer nmsWorld,
            Map<Long, Chunk> modifiedChunks,
            Map<Long, Chunk> syncChunks,
            LongCoordQueue queue) {
        for (Chunk chunk : modifiedChunks.values()) {
            int baseX = chunk.locX << 4;
            int baseZ = chunk.locZ << 4;
            ChunkSection[] sections = chunk.getSections();

            for (int sy = 0; sy < sections.length; sy++) {
                ChunkSection section = sections[sy];
                if (section == null || section.a()) {
                    continue;
                }

                int baseY = sy << 4;
                char[] blockIds = section.getIdArray();
                for (int ly = 0; ly < 16; ly++) {
                    int yOffset = ly << 8;
                    for (int lz = 0; lz < 16; lz++) {
                        int yzOffset = yOffset | (lz << 4);
                        for (int lx = 0; lx < 16; lx++) {
                            if (blockIds[yzOffset | lx] == 0) {
                                continue;
                            }
                            int emitted = section.b(lx, ly, lz).r();
                            if (emitted > 0) {
                                section.b(lx, ly, lz, emitted);
                                queue.add(baseX + lx, baseY + ly, baseZ + lz);
                            }
                        }
                    }
                }
            }

            // Pull in block light from already-loaded adjacent chunks that were not part of this edit.
            for (int[] dir : HORIZONTAL_DIRECTIONS) {
                int ncx = chunk.locX + dir[0];
                int ncz = chunk.locZ + dir[1];
                long neighborKey = LongHash.toLong(ncx, ncz);
                if (modifiedChunks.containsKey(neighborKey)) {
                    continue;
                }
                Chunk neighborChunk = getLoadedChunk(nmsWorld, syncChunks, ncx, ncz);
                if (neighborChunk == null) {
                    continue;
                }

                int neighborBaseX = ncx << 4;
                int neighborBaseZ = ncz << 4;
                ChunkSection[] neighborSections = neighborChunk.getSections();
                for (int sy = 0; sy < neighborSections.length; sy++) {
                    ChunkSection nSec = neighborSections[sy];
                    if (nSec == null || sections[sy] == null) {
                        continue;
                    }
                    int baseY = sy << 4;
                    int fixedLocal = dir[0] != 0 ? (dir[0] > 0 ? 0 : 15) : (dir[1] > 0 ? 0 : 15);
                    for (int ly = 0; ly < 16; ly++) {
                        for (int i = 0; i < 16; i++) {
                            int nlx = dir[0] != 0 ? fixedLocal : i;
                            int nlz = dir[0] != 0 ? i : fixedLocal;
                            if (nSec.e(nlx, ly, nlz) > 1) {
                                queue.add(neighborBaseX + nlx, baseY + ly, neighborBaseZ + nlz);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void seedSkyLight(
            WorldServer nmsWorld,
            Map<Long, Chunk> modifiedChunks,
            Map<Long, Chunk> syncChunks,
            LongCoordQueue queue) {
        for (Chunk chunk : modifiedChunks.values()) {
            int baseX = chunk.locX << 4;
            int baseZ = chunk.locZ << 4;
            ChunkSection[] sections = chunk.getSections();

            for (int sy = 0; sy < sections.length; sy++) {
                ChunkSection section = sections[sy];
                if (section == null) {
                    continue;
                }
                int baseY = sy << 4;

                for (int ly = 0; ly < 16; ly++) {
                    int wy = baseY + ly;
                    for (int lz = 0; lz < 16; lz++) {
                        int wz = baseZ + lz;
                        for (int lx = 0; lx < 16; lx++) {
                            int wx = baseX + lx;
                            int curLight = section.d(lx, ly, lz);

                            if (curLight < 14) {
                                int opacity = section.b(lx, ly, lz).p();
                                if (opacity < 15) {
                                    int bestFromOpenOrOutside = maxExternalSkyLight(nmsWorld, modifiedChunks, syncChunks, wx, wy, wz);
                                    int seeded = bestFromOpenOrOutside - Math.max(1, opacity);
                                    if (seeded > curLight) {
                                        curLight = seeded;
                                        section.a(lx, ly, lz, curLight);
                                        if (curLight > 1) {
                                            queue.add(wx, wy, wz);
                                        }
                                        continue;
                                    }
                                }
                            }

                            if (curLight > 1 && hasDarkerNonOpaqueNeighbor(nmsWorld, syncChunks, wx, wy, wz, curLight)) {
                                queue.add(wx, wy, wz);
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean hasDarkerNonOpaqueNeighbor(
            WorldServer nmsWorld,
            Map<Long, Chunk> syncChunks,
            int wx,
            int wy,
            int wz,
            int curLight) {
        for (int[] dir : HORIZONTAL_DIRECTIONS) {
            int nx = wx + dir[0];
            int nz = wz + dir[1];
            Chunk nChunk = getLoadedChunk(nmsWorld, syncChunks, nx >> 4, nz >> 4);
            if (nChunk == null) {
                continue;
            }
            ChunkSection nSec = nChunk.getSections()[wy >> 4];
            if (nSec == null) {
                continue;
            }
            int nlx = nx & 15;
            int nly = wy & 15;
            int nlz = nz & 15;
            if (nSec.d(nlx, nly, nlz) < curLight - 1 && nSec.b(nlx, nly, nlz).p() < 15) {
                return true;
            }
        }

        if (curLight < 15 && wy > 0) {
            int ny = wy - 1;
            Chunk nChunk = getLoadedChunk(nmsWorld, syncChunks, wx >> 4, wz >> 4);
            if (nChunk != null) {
                ChunkSection nSec = nChunk.getSections()[ny >> 4];
                if (nSec != null) {
                    int lx = wx & 15;
                    int nly = ny & 15;
                    int lz = wz & 15;
                    if (nSec.d(lx, nly, lz) < curLight - 1 && nSec.b(lx, nly, lz).p() < 15) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static int maxExternalSkyLight(
            WorldServer nmsWorld,
            Map<Long, Chunk> modifiedChunks,
            Map<Long, Chunk> syncChunks,
            int wx,
            int wy,
            int wz) {
        int maxLight = 0;

        for (int[] dir : HORIZONTAL_DIRECTIONS) {
            int nx = wx + dir[0];
            int nz = wz + dir[1];
            int ncx = nx >> 4;
            int ncz = nz >> 4;
            Chunk nChunk = getLoadedChunk(nmsWorld, syncChunks, ncx, ncz);
            int neighborLight;
            if (nChunk == null) {
                // Unloaded neighboring void chunk is open to sky.
                neighborLight = 15;
            } else {
                ChunkSection nSec = nChunk.getSections()[wy >> 4];
                if (nSec == null) {
                    neighborLight = wy >= nChunk.b(nx & 15, nz & 15) ? 15 : 0;
                } else if (!modifiedChunks.containsKey(LongHash.toLong(ncx, ncz))) {
                    neighborLight = nSec.d(nx & 15, wy & 15, nz & 15);
                } else {
                    neighborLight = 0;
                }
            }
            if (neighborLight > maxLight) {
                maxLight = neighborLight;
                if (maxLight == 15) {
                    return 15;
                }
            }
        }

        if (wy < MAX_WORLD_Y) {
            int ny = wy + 1;
            Chunk nChunk = getLoadedChunk(nmsWorld, syncChunks, wx >> 4, wz >> 4);
            if (nChunk != null) {
                ChunkSection nSec = nChunk.getSections()[ny >> 4];
                if (nSec == null && ny >= nChunk.b(wx & 15, wz & 15)) {
                    return 15;
                }
            }
        }

        return maxLight;
    }

    private static void propagateLight(
            WorldServer nmsWorld,
            Map<Long, Chunk> syncChunks,
            LongCoordQueue queue,
            boolean skyLight) {
        while (!queue.isEmpty()) {
            long packed = queue.poll();
            int x = unpackX(packed);
            int y = unpackY(packed);
            int z = unpackZ(packed);

            Chunk chunk = getLoadedChunk(nmsWorld, syncChunks, x >> 4, z >> 4);
            if (chunk == null) {
                continue;
            }
            ChunkSection section = chunk.getSections()[y >> 4];
            if (section == null) {
                continue;
            }

            int curLight = skyLight
                    ? section.d(x & 15, y & 15, z & 15)
                    : section.e(x & 15, y & 15, z & 15);
            if (curLight <= 1) {
                continue;
            }

            for (int[] dir : CARDINAL_DIRECTIONS) {
                int nx = x + dir[0];
                int ny = y + dir[1];
                int nz = z + dir[2];
                if (ny < 0 || ny > MAX_WORLD_Y) {
                    continue;
                }

                int ncx = nx >> 4;
                int ncz = nz >> 4;
                Chunk nChunk = getLoadedChunk(nmsWorld, syncChunks, ncx, ncz);
                if (nChunk == null) {
                    continue;
                }

                ChunkSection nSec = nChunk.getSections()[ny >> 4];
                if (nSec == null) {
                    // Never allocate empty void sections during relighting.
                    continue;
                }

                int nlx = nx & 15;
                int nly = ny & 15;
                int nlz = nz & 15;
                int opacity = Math.max(1, nSec.b(nlx, nly, nlz).p());
                int nextLight = curLight - opacity;
                if (nextLight <= 0) {
                    continue;
                }

                int existing = skyLight
                        ? nSec.d(nlx, nly, nlz)
                        : nSec.e(nlx, nly, nlz);
                if (nextLight > existing) {
                    if (skyLight) {
                        nSec.a(nlx, nly, nlz, nextLight);
                    } else {
                        nSec.b(nlx, nly, nlz, nextLight);
                    }
                    syncChunks.putIfAbsent(LongHash.toLong(ncx, ncz), nChunk);
                    if (nextLight > 1) {
                        queue.add(nx, ny, nz);
                    }
                }
            }
        }
    }

    private static Chunk getLoadedChunk(WorldServer nmsWorld, Map<Long, Chunk> cache, int cx, int cz) {
        long key = LongHash.toLong(cx, cz);
        Chunk cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        if (nmsWorld.chunkProviderServer == null) {
            return null;
        }
        return nmsWorld.chunkProviderServer.getChunkIfLoaded(cx, cz);
    }

    private static void removeTileEntity(WorldServer nmsWorld, Chunk nmsChunk, BlockPosition pos) {
        TileEntity existing = nmsChunk.tileEntities.get(pos);
        if (existing instanceof IInventory) {
            IInventory inventory = (IInventory) existing;
            for (HumanEntity viewer : new ArrayList<>(inventory.getViewers())) {
                viewer.closeInventory();
            }
            inventory.l();
        }
        nmsWorld.t(pos);
    }

    private static IBlockData resolveBlockData(Block nmsBlock, int legacyData) {
        try {
            return nmsBlock.fromLegacyData(legacyData);
        } catch (IllegalArgumentException ex) {
            return nmsBlock.getBlockData();
        }
    }

    static NBTBase toNmsTag(Tag tag) {
        if (tag == null || tag instanceof EndTag) {
            return null;
        }
        if (tag instanceof CompoundTag) {
            NBTTagCompound compound = new NBTTagCompound();
            for (Map.Entry<String, Tag> entry : ((CompoundTag) tag).getValue().entrySet()) {
                NBTBase child = toNmsTag(entry.getValue());
                if (child != null) {
                    compound.set(entry.getKey(), child);
                }
            }
            return compound;
        }
        if (tag instanceof ByteTag) {
            return new NBTTagByte(((ByteTag) tag).getValue());
        }
        if (tag instanceof ShortTag) {
            return new NBTTagShort(((ShortTag) tag).getValue());
        }
        if (tag instanceof IntTag) {
            return new NBTTagInt(((IntTag) tag).getValue());
        }
        if (tag instanceof LongTag) {
            return new NBTTagLong(((LongTag) tag).getValue());
        }
        if (tag instanceof FloatTag) {
            return new NBTTagFloat(((FloatTag) tag).getValue());
        }
        if (tag instanceof DoubleTag) {
            return new NBTTagDouble(((DoubleTag) tag).getValue());
        }
        if (tag instanceof ByteArrayTag) {
            byte[] value = ((ByteArrayTag) tag).getValue();
            return new NBTTagByteArray(value == null ? new byte[0] : value.clone());
        }
        if (tag instanceof IntArrayTag) {
            int[] value = ((IntArrayTag) tag).getValue();
            return new NBTTagIntArray(value == null ? new int[0] : value.clone());
        }
        if (tag instanceof StringTag) {
            return new NBTTagString(((StringTag) tag).getValue());
        }
        if (tag instanceof ListTag) {
            NBTTagList list = new NBTTagList();
            for (Tag element : ((ListTag) tag).getValue()) {
                NBTBase child = toNmsTag(element);
                if (child != null) {
                    list.add(child);
                }
            }
            return list;
        }
        throw new IllegalArgumentException("Unsupported JNBT tag type: " + tag.getClass().getName());
    }

    static long packCoord(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) y & 0xFFFL) << 26) | ((long) z & 0x3FFFFFFL);
    }

    static int unpackX(long packed) {
        return (int) (packed >> 38);
    }

    static int unpackY(long packed) {
        return (int) ((packed >> 26) & 0xFFFL);
    }

    static int unpackZ(long packed) {
        return (int) ((packed << 38) >> 38);
    }

    @FunctionalInterface
    interface ChunkLoader {
        Chunk loadChunk(int cx, int cz);
    }

    private static final class LongCoordQueue {
        private long[] data = new long[4096];
        private int head = 0;
        private int tail = 0;
        private int size = 0;

        boolean isEmpty() {
            return size == 0;
        }

        void clear() {
            head = 0;
            tail = 0;
            size = 0;
        }

        void add(int x, int y, int z) {
            if (size == data.length) {
                grow();
            }
            data[tail] = packCoord(x, y, z);
            tail = (tail + 1) & (data.length - 1);
            size++;
        }

        long poll() {
            long value = data[head];
            head = (head + 1) & (data.length - 1);
            size--;
            return value;
        }

        private void grow() {
            int oldCap = data.length;
            long[] next = new long[oldCap << 1];
            int right = oldCap - head;
            System.arraycopy(data, head, next, 0, right);
            System.arraycopy(data, 0, next, right, head);
            data = next;
            head = 0;
            tail = oldCap;
        }
    }
}
