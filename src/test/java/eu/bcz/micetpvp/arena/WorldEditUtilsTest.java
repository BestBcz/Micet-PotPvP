package eu.bcz.micetpvp.arena;

import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.BlockVector2D;
import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.world.World;
import org.bukkit.Material;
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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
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
    public void clearRegionUsesFastModeAndFlushesChunksWithoutDroppingBeds() {
        FakeWorldState state = new FakeWorldState();
        state.blocks.put(new BlockVector(1300, 80, 1300), new BaseBlock(BED_BLOCK_ID, 3));
        state.blocks.put(new BlockVector(1301, 80, 1300), new BaseBlock(BED_BLOCK_ID, 11));
        state.blocks.put(new BlockVector(1300, 81, 1300), new BaseBlock(WOOD_ID, 0));

        World world = state.createMockWorld();
        EditSession session = WorldEdit.getInstance().getEditSessionFactory().getEditSession(world, Integer.MAX_VALUE);

        WorldEditUtils.clearRegion(world, session, new Vector(1300, 80, 1300), new Vector(1301, 81, 1300));

        assertEquals(0, state.blockAt(1300, 80, 1300).getId());
        assertEquals(0, state.blockAt(1301, 80, 1300).getId());
        assertEquals(0, state.blockAt(1300, 81, 1300).getId());
        assertEquals(0, state.droppedBeds.get());
        assertFalse(state.notifyFlags.isEmpty());
        assertFalse(state.notifyFlags.contains(Boolean.TRUE));
        assertTrue(state.refreshedChunks.contains(new BlockVector2D(1300 >> 4, 1300 >> 4)));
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
