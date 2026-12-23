package eu.bcz.micetpvp.arena;

import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.BlockVector2D;
import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.world.World;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Matchers.any;
import static org.mockito.Matchers.anyBoolean;
import static org.mockito.Matchers.anyInt;
import static org.mockito.Matchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class WorldEditUtilsTest {

    // Mirrors net.minecraft.server.v1_7_R4.BlockBed.a: 0=+Z, 1=-X, 2=-Z, 3=+X
    private static final int[][] BED_DIRECTION_OFFSETS = {
        { 0, 1 },
        { -1, 0 },
        { 0, -1 },
        { 1, 0 }
    };

    private static final int BED_BLOCK_ID = Material.BED_BLOCK.getId();
    private static final int WOOD_ID = Material.WOOD.getId();
    private static final int CHEST_ID = Material.CHEST.getId();

    @Test
    public void pasteWithoutFastModeReproducesXAxisBedDrop() throws Exception {
        FakeWorldState state = new FakeWorldState();
        World world = state.createMockWorld();
        EditSession session = WorldEdit.getInstance().getEditSessionFactory().getEditSession(world, Integer.MAX_VALUE);

        CuboidClipboard clipboard = createEnclosedXAxisBedClipboard();
        clipboard.setOffset(new Vector(0, 0, 0));
        Vector pasteAt = new Vector(1300, 80, 1300);

        clipboard.paste(session, pasteAt, true);

        assertEquals(0, state.blockAt(1300, 80, 1300).getId());
        assertEquals(0, state.blockAt(1301, 80, 1300).getId());
        assertEquals(1, state.droppedBeds.get());
    }

    @Test
    public void pasteClipboardPreservesXAxisBedAndFlushesChunks() throws Exception {
        FakeWorldState state = new FakeWorldState();
        World world = state.createMockWorld();
        EditSession session = WorldEdit.getInstance().getEditSessionFactory().getEditSession(world, Integer.MAX_VALUE);

        CuboidClipboard clipboard = createEnclosedXAxisBedClipboard();
        clipboard.setOffset(new Vector(-7, -3, -4));
        Vector pasteAt = new Vector(1300, 80, 1300);

        WorldEditUtils.pasteClipboard(clipboard, session, pasteAt);

        assertEquals(new Vector(0, 0, 0), clipboard.getOffset());
        assertEquals(BED_BLOCK_ID, state.blockAt(1300, 80, 1300).getId());
        assertEquals(3, state.blockAt(1300, 80, 1300).getData());
        assertEquals(BED_BLOCK_ID, state.blockAt(1301, 80, 1300).getId());
        assertEquals(11, state.blockAt(1301, 80, 1300).getData());
        assertEquals(WOOD_ID, state.blockAt(1300, 80, 1301).getId());
        assertEquals(WOOD_ID, state.blockAt(1300, 81, 1300).getId());
        assertEquals(WOOD_ID, state.blockAt(1301, 80, 1301).getId());
        assertEquals(WOOD_ID, state.blockAt(1301, 81, 1300).getId());
        assertEquals(0, state.droppedBeds.get());
        assertFalse(state.notifyFlags.isEmpty());
        assertFalse(state.notifyFlags.contains(Boolean.TRUE));
        assertTrue(state.refreshedChunks.contains(new BlockVector2D(1300 >> 4, 1300 >> 4)));
    }

    @Test
    public void modelSlotBoundsStayIsolatedAcrossNeighborsAndHandleMissingOrLargeSchematics() {
        ArenaSchematic slot5 = new ArenaSchematic("TestBedWars");
        slot5.setGridIndex(5); // startX = 1000 - 1500 = -500

        assertEquals(new Vector(-500, 0, 1000), slot5.getModelSlotLower());
        assertEquals(new Vector(-201, 255, 1299), slot5.getModelSlotUpper(null));
        assertEquals(new Vector(-201, 255, 1299), slot5.getModelSlotUpper(new Vector(80, 40, 90)));
        // Oversized X is clamped to avoid spilling into gridIndex=4 (x=-200), while oversized Z expands.
        assertEquals(new Vector(-201, 255, 1449), slot5.getModelSlotUpper(new Vector(400, 60, 450)));
    }

    @Test
    public void clearWorldRegionClearsNegativeXModelSlotWithoutTouchingNeighborSlots() {
        ArenaSchematic slot5 = new ArenaSchematic("DeletedMap");
        slot5.setGridIndex(5); // X: [-500, -201], Z: [1000, 1299]

        org.bukkit.World bukkitWorld = mock(org.bukkit.World.class);
        when(bukkitWorld.getMaxHeight()).thenReturn(256);

        // Border chunk cx=-32 (world X: -512..-497), cz=62 (world Z: 992..1007)
        // Contains both slot 5 block at (-500, 80, 1000) and neighbor slot 6 block at (-501, 80, 1000).
        Chunk westBorderChunk = mock(Chunk.class);
        ChunkSnapshot westSnapshot = mock(ChunkSnapshot.class);
        when(westSnapshot.isSectionEmpty(anyInt())).thenReturn(true);
        when(westSnapshot.isSectionEmpty(80 >> 4)).thenReturn(false);
        when(westSnapshot.getBlockTypeId(12, 80, 8)).thenReturn(CHEST_ID); // x=-500, z=1000 (inside slot 5)
        when(westSnapshot.getBlockTypeId(11, 80, 8)).thenReturn(WOOD_ID);  // x=-501, z=1000 (slot 6 neighbor)

        Block insideChestBlock = mock(Block.class);
        Chest chestState = mock(Chest.class);
        Inventory chestInv = mock(Inventory.class);
        when(insideChestBlock.getState()).thenReturn(chestState);
        when(chestState.getInventory()).thenReturn(chestInv);
        Block neighborBlock = mock(Block.class);

        when(westBorderChunk.getChunkSnapshot(false, false, false)).thenReturn(westSnapshot);
        when(westBorderChunk.getBlock(12, 80, 8)).thenReturn(insideChestBlock);
        when(westBorderChunk.getBlock(11, 80, 8)).thenReturn(neighborBlock);

        Item droppedItemInside = mock(Item.class);
        when(droppedItemInside.getLocation()).thenReturn(new Location(bukkitWorld, -499.5, 80.5, 1000.5)); // block x=-500
        Item droppedItemNeighbor = mock(Item.class);
        when(droppedItemNeighbor.getLocation()).thenReturn(new Location(bukkitWorld, -500.5, 80.5, 1000.5)); // block x=-501
        Player adminInside = mock(Player.class);
        when(adminInside.getLocation()).thenReturn(new Location(bukkitWorld, -499.5, 85.0, 1002.5)); // block x=-500
        when(westBorderChunk.getEntities()).thenReturn(new Entity[] { droppedItemInside, droppedItemNeighbor, adminInside });

        // Border chunk cx=-13 (world X: -208..-193), cz=62: loaded=false on disk, empty chunk to verify unloadChunkRequest
        Chunk emptyExistingChunk = mock(Chunk.class);
        ChunkSnapshot emptySnapshot = mock(ChunkSnapshot.class);
        when(emptySnapshot.isSectionEmpty(anyInt())).thenReturn(true);
        when(emptyExistingChunk.getChunkSnapshot(false, false, false)).thenReturn(emptySnapshot);
        when(emptyExistingChunk.getEntities()).thenReturn(new Entity[0]);

        when(bukkitWorld.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        when(bukkitWorld.loadChunk(anyInt(), anyInt(), eq(false))).thenReturn(false);
        when(bukkitWorld.isChunkLoaded(-32, 62)).thenReturn(true);
        when(bukkitWorld.getChunkAt(-32, 62)).thenReturn(westBorderChunk);
        when(bukkitWorld.loadChunk(-13, 62, false)).thenReturn(true);
        when(bukkitWorld.getChunkAt(-13, 62)).thenReturn(emptyExistingChunk);

        WorldEditUtils.clearWorldRegion(bukkitWorld, slot5.getModelSlotLower(), slot5.getModelSlotUpper(null));

        verify(chestInv).clear();
        verify(insideChestBlock).setTypeIdAndData(0, (byte) 0, false);
        verify(neighborBlock, never()).setTypeIdAndData(anyInt(), any(Byte.class), anyBoolean());
        verify(droppedItemInside).remove();
        verify(droppedItemNeighbor, never()).remove();
        verify(adminInside, never()).remove();
        verify(bukkitWorld).refreshChunk(-32, 62);
        verify(bukkitWorld, never()).refreshChunk(-13, 62);
        verify(bukkitWorld).unloadChunkRequest(-13, 62);
    }

    private static CuboidClipboard createEnclosedXAxisBedClipboard() {
        CuboidClipboard clipboard = new CuboidClipboard(new Vector(3, 2, 3));
        // Foot at (0,0,0) facing East (+X, data=3), Head at (1,0,0) (data=3|8=11)
        clipboard.setBlock(new Vector(0, 0, 0), new BaseBlock(BED_BLOCK_ID, 3));
        clipboard.setBlock(new Vector(1, 0, 0), new BaseBlock(BED_BLOCK_ID, 11));
        // Surrounding bed defence blocks at +Z and +Y
        clipboard.setBlock(new Vector(0, 0, 1), new BaseBlock(WOOD_ID, 0));
        clipboard.setBlock(new Vector(0, 1, 0), new BaseBlock(WOOD_ID, 0));
        clipboard.setBlock(new Vector(1, 0, 1), new BaseBlock(WOOD_ID, 0));
        clipboard.setBlock(new Vector(1, 1, 0), new BaseBlock(WOOD_ID, 0));
        return clipboard;
    }

    private static final class FakeWorldState {
        final Map<BlockVector, BaseBlock> blocks = new HashMap<>();
        final List<Boolean> notifyFlags = new ArrayList<>();
        final Set<BlockVector2D> refreshedChunks = new HashSet<>();
        final AtomicInteger droppedBeds = new AtomicInteger();

        BaseBlock blockAt(int x, int y, int z) {
            BaseBlock block = blocks.get(new BlockVector(x, y, z));
            return block == null ? new BaseBlock(0) : block;
        }

        World createMockWorld() {
            World world = mock(World.class);
            when(world.getMaxY()).thenReturn(255);
            when(world.isValidBlockType(anyInt())).thenReturn(true);
            when(world.getBlock(any(Vector.class))).thenAnswer(inv -> {
                Vector v = (Vector) inv.getArguments()[0];
                return blockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
            });
            when(world.getLazyBlock(any(Vector.class))).thenAnswer(inv -> {
                Vector v = (Vector) inv.getArguments()[0];
                return blockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
            });
            try {
                when(world.setBlock(any(Vector.class), any(BaseBlock.class), anyBoolean())).thenAnswer(inv -> {
                    Vector pos = (Vector) inv.getArguments()[0];
                    BaseBlock block = (BaseBlock) inv.getArguments()[1];
                    boolean notifyAndLight = (Boolean) inv.getArguments()[2];
                    notifyFlags.add(notifyAndLight);
                    blocks.put(pos.toBlockVector(), block);
                    if (notifyAndLight) {
                        applyNeighborBedPhysics(pos.getBlockX(), pos.getBlockY(), pos.getBlockZ());
                    }
                    return true;
                });
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
            doAnswer(inv -> {
                @SuppressWarnings("unchecked")
                Iterable<BlockVector2D> chunks = (Iterable<BlockVector2D>) inv.getArguments()[0];
                for (BlockVector2D chunk : chunks) {
                    refreshedChunks.add(chunk);
                }
                return null;
            }).when(world).fixAfterFastMode(any(Iterable.class));
            return world;
        }

        private void applyNeighborBedPhysics(int x, int y, int z) {
            int[][] neighbors = {
                { x - 1, y, z }, { x + 1, y, z },
                { x, y - 1, z }, { x, y + 1, z },
                { x, y, z - 1 }, { x, y, z + 1 }
            };
            for (int[] n : neighbors) {
                doBedPhysics(n[0], n[1], n[2]);
            }
        }

        private void doBedPhysics(int x, int y, int z) {
            BaseBlock current = blockAt(x, y, z);
            if (current.getId() != BED_BLOCK_ID) {
                return;
            }
            int data = current.getData();
            int dir = data & 3;
            boolean isHead = (data & 8) != 0;
            int dx = BED_DIRECTION_OFFSETS[dir][0];
            int dz = BED_DIRECTION_OFFSETS[dir][1];
            int otherX = isHead ? x - dx : x + dx;
            int otherZ = isHead ? z - dz : z + dz;
            if (blockAt(otherX, y, otherZ).getId() != BED_BLOCK_ID) {
                blocks.put(new BlockVector(x, y, z), new BaseBlock(0));
                if (!isHead) {
                    droppedBeds.incrementAndGet();
                }
            }
        }
    }
}
