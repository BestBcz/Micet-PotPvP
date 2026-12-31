package eu.bcz.micetpvp.arena;

import com.sk89q.jnbt.ByteArrayTag;
import com.sk89q.jnbt.ByteTag;
import com.sk89q.jnbt.CompoundTag;
import com.sk89q.jnbt.DoubleTag;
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
import net.minecraft.server.v1_8_R3.BlockBed;
import net.minecraft.server.v1_8_R3.BlockDoor;
import net.minecraft.server.v1_8_R3.BlockPosition;
import net.minecraft.server.v1_8_R3.Blocks;
import net.minecraft.server.v1_8_R3.Chunk;
import net.minecraft.server.v1_8_R3.ChunkProviderServer;
import net.minecraft.server.v1_8_R3.ChunkSection;
import net.minecraft.server.v1_8_R3.DispenserRegistry;
import net.minecraft.server.v1_8_R3.EnumDirection;
import net.minecraft.server.v1_8_R3.EnumSkyBlock;
import net.minecraft.server.v1_8_R3.IBlockData;
import net.minecraft.server.v1_8_R3.NBTTagCompound;
import net.minecraft.server.v1_8_R3.NBTTagList;
import net.minecraft.server.v1_8_R3.PlayerChunkMap;
import net.minecraft.server.v1_8_R3.TileEntity;
import net.minecraft.server.v1_8_R3.TileEntityChest;
import net.minecraft.server.v1_8_R3.TileEntitySign;
import net.minecraft.server.v1_8_R3.TileEntitySkull;
import net.minecraft.server.v1_8_R3.WorldProvider;
import net.minecraft.server.v1_8_R3.WorldServer;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_8_R3.CraftChunk;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.util.LongHash;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.junit.BeforeClass;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Matchers.any;
import static org.mockito.Matchers.anyInt;
import static org.mockito.Matchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class FastArenaPasterTest {

    @BeforeClass
    public static void bootstrapNmsBlocks() {
        DispenserRegistry.c();
    }

    @Test
    public void coordPackingRoundTripsPositiveNegativeAndBoundaryCoordinates() {
        int[][] coords = {
            { 0, 0, 0 },
            { 1300, 80, 1300 },
            { -500, 255, 1000 },
            { -123456, 64, -654321 },
            { 29999999, 128, -29999999 }
        };

        for (int[] c : coords) {
            long packed = FastArenaPaster.packCoord(c[0], c[1], c[2]);
            assertEquals("x for " + Arrays.toString(c), c[0], FastArenaPaster.unpackX(packed));
            assertEquals("y for " + Arrays.toString(c), c[1], FastArenaPaster.unpackY(packed));
            assertEquals("z for " + Arrays.toString(c), c[2], FastArenaPaster.unpackZ(packed));
        }
    }

    @Test
    public void toNmsTagConvertsAllSupportedTypesAndClonesArrays() {
        byte[] rawBytes = new byte[] { 1, 2, 3 };
        int[] rawInts = new int[] { 10, 20, 30 };
        Map<String, Tag> root = new HashMap<>();
        root.put("b", new ByteTag((byte) 3));
        root.put("s", new ShortTag((short) 42));
        root.put("i", new IntTag(99));
        root.put("l", new LongTag(123456789L));
        root.put("f", new FloatTag(1.5f));
        root.put("d", new DoubleTag(2.25d));
        root.put("str", new StringTag("hello"));
        root.put("ba", new ByteArrayTag(rawBytes));
        root.put("ia", new IntArrayTag(rawInts));
        root.put("list", new ListTag(StringTag.class, Arrays.asList(new StringTag("a"), new StringTag("b"))));

        NBTTagCompound converted = (NBTTagCompound) FastArenaPaster.toNmsTag(new CompoundTag(root));
        assertEquals((byte) 3, converted.getByte("b"));
        assertEquals((short) 42, converted.getShort("s"));
        assertEquals(99, converted.getInt("i"));
        assertEquals(123456789L, converted.getLong("l"));
        assertEquals(1.5f, converted.getFloat("f"), 0.0001f);
        assertEquals(2.25d, converted.getDouble("d"), 0.0001d);
        assertEquals("hello", converted.getString("str"));
        assertArrayEquals(rawBytes, converted.getByteArray("ba"));
        assertArrayEquals(rawInts, converted.getIntArray("ia"));
        assertNotSame(rawBytes, converted.getByteArray("ba"));
        assertNotSame(rawInts, converted.getIntArray("ia"));

        NBTTagList list = converted.getList("list", 8);
        assertEquals(2, list.size());
        assertEquals("a", list.getString(0));
        assertEquals("b", list.getString(1));
    }

    @Test
    public void fastPastePreservesBedsDoorsTileEntityNbtWithoutCallingVanillaLightingOrPhysics() throws Exception {
        FakeNmsWorld world = new FakeNmsWorld();

        CuboidClipboard clipboard = new CuboidClipboard(new Vector(6, 4, 6));
        clipboard.setOffset(new Vector(-3, -2, -1));

        // Enclosed X-axis bed: foot at (1,0,1) facing East (+X, data=3), head at (2,0,1) (data=11)
        clipboard.setBlock(new Vector(1, 0, 1), new BaseBlock(Material.BED_BLOCK.getId(), 3));
        clipboard.setBlock(new Vector(2, 0, 1), new BaseBlock(Material.BED_BLOCK.getId(), 11));
        clipboard.setBlock(new Vector(1, 0, 2), new BaseBlock(Material.WOOD.getId(), 0));
        clipboard.setBlock(new Vector(2, 0, 2), new BaseBlock(Material.WOOD.getId(), 0));
        clipboard.setBlock(new Vector(1, 1, 1), new BaseBlock(Material.WOOD.getId(), 0));
        clipboard.setBlock(new Vector(2, 1, 1), new BaseBlock(Material.WOOD.getId(), 0));

        // Two-block wooden door at (4,0,1) and (4,1,1)
        clipboard.setBlock(new Vector(4, 0, 1), new BaseBlock(Material.WOODEN_DOOR.getId(), 1));
        clipboard.setBlock(new Vector(4, 1, 1), new BaseBlock(Material.WOODEN_DOOR.getId(), 8));

        // Player skull spawn marker with NBT at (0,2,0)
        Map<String, Tag> skullNbt = new HashMap<>();
        skullNbt.put("id", new StringTag("Skull"));
        skullNbt.put("SkullType", new ByteTag((byte) 3));
        skullNbt.put("Rot", new ByteTag((byte) 8));
        skullNbt.put("x", new IntTag(0));
        skullNbt.put("y", new IntTag(2));
        skullNbt.put("z", new IntTag(0));
        clipboard.setBlock(new Vector(0, 2, 0), new BaseBlock(Material.SKULL.getId(), 1, new CompoundTag(skullNbt)));

        // Chest with item NBT at (0,0,4)
        Map<String, Tag> itemNbt = new HashMap<>();
        itemNbt.put("id", new StringTag("minecraft:diamond_sword"));
        itemNbt.put("Count", new ByteTag((byte) 1));
        itemNbt.put("Damage", new ShortTag((short) 0));
        itemNbt.put("Slot", new ByteTag((byte) 0));
        Map<String, Tag> chestNbt = new HashMap<>();
        chestNbt.put("id", new StringTag("Chest"));
        chestNbt.put("Items", new ListTag(CompoundTag.class, Collections.singletonList(new CompoundTag(itemNbt))));
        clipboard.setBlock(new Vector(0, 0, 4), new BaseBlock(Material.CHEST.getId(), 3, new CompoundTag(chestNbt)));

        // Wall sign with text NBT at (3,1,4)
        Map<String, Tag> signNbt = new HashMap<>();
        signNbt.put("id", new StringTag("Sign"));
        signNbt.put("Text1", new StringTag("\"Team 1\""));
        signNbt.put("Text2", new StringTag("\"Spawn\""));
        signNbt.put("Text3", new StringTag("\"\""));
        signNbt.put("Text4", new StringTag("\"\""));
        clipboard.setBlock(new Vector(3, 1, 4), new BaseBlock(Material.WALL_SIGN.getId(), 2, new CompoundTag(signNbt)));

        int originX = 1300;
        int originY = 80;
        int originZ = 1300;
        FastArenaPaster.pasteToWorldServer(
                world.worldServer,
                world::getOrCreateChunk,
                clipboard,
                originX,
                originY,
                originZ,
                clipboard.getWidth(),
                clipboard.getHeight(),
                clipboard.getLength(),
                originY,
                originY + clipboard.getHeight() - 1);

        // Verify bed foot + head survived intact
        IBlockData bedFoot = world.getBlockData(1301, 80, 1301);
        IBlockData bedHead = world.getBlockData(1302, 80, 1301);
        assertEquals(Blocks.BED, bedFoot.getBlock());
        assertEquals(BlockBed.EnumBedPart.FOOT, bedFoot.get(BlockBed.PART));
        assertEquals(EnumDirection.EAST, bedFoot.get(BlockBed.FACING));
        assertEquals(Blocks.BED, bedHead.getBlock());
        assertEquals(BlockBed.EnumBedPart.HEAD, bedHead.get(BlockBed.PART));
        assertEquals(EnumDirection.EAST, bedHead.get(BlockBed.FACING));

        // Verify two-block door halves survived intact
        IBlockData doorLower = world.getBlockData(1304, 80, 1301);
        IBlockData doorUpper = world.getBlockData(1304, 81, 1301);
        assertEquals(Blocks.WOODEN_DOOR, doorLower.getBlock());
        assertEquals(BlockDoor.EnumDoorHalf.LOWER, doorLower.get(BlockDoor.HALF));
        assertEquals(Blocks.WOODEN_DOOR, doorUpper.getBlock());
        assertEquals(BlockDoor.EnumDoorHalf.UPPER, doorUpper.get(BlockDoor.HALF));

        // Verify Skull TileEntity NBT and translated world coordinates
        TileEntity skullTe = world.getTileEntity(1300, 82, 1300);
        assertTrue(skullTe instanceof TileEntitySkull);
        TileEntitySkull skull = (TileEntitySkull) skullTe;
        assertEquals(3, skull.getSkullType());
        NBTTagCompound savedSkull = new NBTTagCompound();
        skull.b(savedSkull);
        assertEquals((byte) 8, savedSkull.getByte("Rot"));
        assertEquals(new BlockPosition(1300, 82, 1300), skull.getPosition());

        // Verify Chest TileEntity NBT and item content
        TileEntity chestTe = world.getTileEntity(1300, 80, 1304);
        assertTrue(chestTe instanceof TileEntityChest);
        TileEntityChest chest = (TileEntityChest) chestTe;
        assertNotNull(chest.getItem(0));
        assertEquals(new BlockPosition(1300, 80, 1304), chest.getPosition());

        // Verify Sign TileEntity NBT
        TileEntity signTe = world.getTileEntity(1303, 81, 1304);
        assertTrue(signTe instanceof TileEntitySign);
        TileEntitySign sign = (TileEntitySign) signTe;
        assertEquals("Team 1", sign.lines[0].c());
        assertEquals("Spawn", sign.lines[1].c());

        // Verify void sections below Y=80 were never allocated
        Chunk chunk = world.getChunkIfLoaded(1300 >> 4, 1300 >> 4);
        assertNotNull(chunk);
        for (int sy = 0; sy < 5; sy++) {
            assertNull("Void section " + sy + " must stay null", chunk.getSections()[sy]);
        }
        assertTrue(chunk.mustSave);
        assertTrue(chunk.a(true));

        // Verify NMS vanilla per-block setTypeAndData / World.c lighting were NEVER invoked
        verify(world.worldServer, never()).setTypeAndData(any(BlockPosition.class), any(IBlockData.class), anyInt());
        verify(world.worldServer, never()).c(any(EnumSkyBlock.class), any(BlockPosition.class));
        verify(world.playerChunkMap).resendArenaChunk(chunk);
    }

    @Test
    public void fastPasteRelightsSkyOverhangsAndTorchLitSealedRoomsWithoutVoidAllocation() {
        FakeNmsWorld world = new FakeNmsWorld();

        // Build a small structure at Y=80:
        // - Open-sided roof overhang at X=1..4, Y=83, Z=1..4 (air underneath at Y=81..82)
        // - Sealed stone box at X=8..12, Y=80..84, Z=1..5 with a torch inside at (10, 81, 3)
        CuboidClipboard clipboard = new CuboidClipboard(new Vector(14, 6, 7));

        // Overhang floor + roof
        for (int x = 1; x <= 4; x++) {
            for (int z = 1; z <= 4; z++) {
                clipboard.setBlock(new Vector(x, 0, z), new BaseBlock(Material.STONE.getId(), 0));
                clipboard.setBlock(new Vector(x, 3, z), new BaseBlock(Material.STONE.getId(), 0));
            }
        }

        // Sealed stone box with torch inside
        for (int x = 8; x <= 12; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 1; z <= 5; z++) {
                    boolean boundary = x == 8 || x == 12 || y == 0 || y == 4 || z == 1 || z == 5;
                    if (boundary) {
                        clipboard.setBlock(new Vector(x, y, z), new BaseBlock(Material.STONE.getId(), 0));
                    }
                }
            }
        }
        clipboard.setBlock(new Vector(10, 1, 3), new BaseBlock(Material.TORCH.getId(), 5));

        int originX = 1600;
        int originY = 80;
        int originZ = 1600;
        FastArenaPaster.pasteToWorldServer(
                world.worldServer,
                world::getOrCreateChunk,
                clipboard,
                originX,
                originY,
                originZ,
                clipboard.getWidth(),
                clipboard.getHeight(),
                clipboard.getLength(),
                originY,
                originY + clipboard.getHeight() - 1);

        // Above overhang roof: full skylight (15)
        assertEquals(15, world.getSkyLight(1602, 84, 1602));
        // Under open-sided overhang: horizontal skylight propagated (> 0 and < 15)
        int underOverhangSky = world.getSkyLight(1602, 81, 1602);
        assertTrue("Expected horizontal skylight under overhang, got " + underOverhangSky,
                underOverhangSky >= 12 && underOverhangSky <= 14);

        // Inside sealed room: zero skylight, torch emits block light (14 at torch, 13 adjacent)
        assertEquals(0, world.getSkyLight(1610, 81, 1603));
        assertEquals(14, world.getEmittedLight(1610, 81, 1603));
        assertEquals(13, world.getEmittedLight(1609, 81, 1603));
        assertEquals(12, world.getEmittedLight(1609, 82, 1603));

        // Void sections below Y=80 remain null
        Chunk chunk = world.getChunkIfLoaded(1600 >> 4, 1600 >> 4);
        for (int sy = 0; sy < 5; sy++) {
            assertNull("Void section " + sy + " must remain null after relighting", chunk.getSections()[sy]);
        }
    }

    @Test
    public void fastPasteLargeFloorOverVoidCompletesRapidlyWithoutCallingWorldC() {
        FakeNmsWorld world = new FakeNmsWorld();

        // 80 x 16 x 80 floor + walls at Y=80 over void (the exact pattern that froze WorldEdit 6.1)
        CuboidClipboard clipboard = new CuboidClipboard(new Vector(80, 16, 80));
        BaseBlock stone = new BaseBlock(Material.STONE.getId(), 0);
        BaseBlock glowstone = new BaseBlock(Material.GLOWSTONE.getId(), 0);
        for (int x = 0; x < 80; x++) {
            for (int z = 0; z < 80; z++) {
                clipboard.setBlock(new Vector(x, 0, z), stone);
                if (x == 0 || x == 79 || z == 0 || z == 79) {
                    for (int y = 1; y < 12; y++) {
                        clipboard.setBlock(new Vector(x, y, z), stone);
                    }
                }
            }
        }
        clipboard.setBlock(new Vector(40, 1, 40), glowstone);

        long startMs = System.currentTimeMillis();
        FastArenaPaster.pasteToWorldServer(
                world.worldServer,
                world::getOrCreateChunk,
                clipboard,
                1300,
                80,
                1300,
                80,
                16,
                80,
                80,
                95);
        long elapsedMs = System.currentTimeMillis() - startMs;

        assertEquals(Blocks.STONE, world.getBlockData(1340, 80, 1340).getBlock());
        assertEquals(15, world.getEmittedLight(1340, 81, 1340));
        assertEquals(14, world.getEmittedLight(1341, 81, 1340));
        assertTrue("Fast paste of 80x16x80 arena took too long: " + elapsedMs + "ms", elapsedMs < 5_000L);
        verify(world.worldServer, never()).c(any(EnumSkyBlock.class), any(BlockPosition.class));
    }

    @Test
    public void reusingSameClipboardAcrossMultipleCopiesKeepsTileEntitiesIsolated() {
        FakeNmsWorld world = new FakeNmsWorld();

        CuboidClipboard clipboard = new CuboidClipboard(new Vector(4, 3, 4));
        clipboard.setBlock(new Vector(0, 0, 0), new BaseBlock(Material.BED_BLOCK.getId(), 3));
        clipboard.setBlock(new Vector(1, 0, 0), new BaseBlock(Material.BED_BLOCK.getId(), 11));

        Map<String, Tag> skullNbt = new HashMap<>();
        skullNbt.put("id", new StringTag("Skull"));
        skullNbt.put("SkullType", new ByteTag((byte) 3));
        skullNbt.put("Rot", new ByteTag((byte) 4));
        clipboard.setBlock(new Vector(2, 1, 2), new BaseBlock(Material.SKULL.getId(), 1, new CompoundTag(skullNbt)));

        FastArenaPaster.pasteToWorldServer(world.worldServer, world::getOrCreateChunk, clipboard,
                1300, 80, 1300, 4, 3, 4, 80, 82);
        FastArenaPaster.pasteToWorldServer(world.worldServer, world::getOrCreateChunk, clipboard,
                1300, 80, 1600, 4, 3, 4, 80, 82);

        TileEntity copy1Skull = world.getTileEntity(1302, 81, 1302);
        TileEntity copy2Skull = world.getTileEntity(1302, 81, 1602);
        assertTrue(copy1Skull instanceof TileEntitySkull);
        assertTrue(copy2Skull instanceof TileEntitySkull);
        assertNotSame(copy1Skull, copy2Skull);
        assertEquals(new BlockPosition(1302, 81, 1302), copy1Skull.getPosition());
        assertEquals(new BlockPosition(1302, 81, 1602), copy2Skull.getPosition());
        assertEquals(Blocks.BED, world.getBlockData(1300, 80, 1300).getBlock());
        assertEquals(Blocks.BED, world.getBlockData(1301, 80, 1300).getBlock());
        assertEquals(Blocks.BED, world.getBlockData(1300, 80, 1600).getBlock());
        assertEquals(Blocks.BED, world.getBlockData(1301, 80, 1600).getBlock());
    }

    @Test
    public void fastClearRegionClearsBlocksContainersEntitiesAndFreesEmptySections() {
        FakeNmsWorld world = new FakeNmsWorld();

        // Populate chunk (81, 81) -> world X: 1296..1311, Z: 1296..1311
        CuboidClipboard clipboard = new CuboidClipboard(new Vector(4, 2, 4));
        Map<String, Tag> itemNbt = new HashMap<>();
        itemNbt.put("id", new StringTag("minecraft:apple"));
        itemNbt.put("Count", new ByteTag((byte) 2));
        itemNbt.put("Damage", new ShortTag((short) 0));
        itemNbt.put("Slot", new ByteTag((byte) 0));
        Map<String, Tag> chestNbt = new HashMap<>();
        chestNbt.put("id", new StringTag("Chest"));
        chestNbt.put("Items", new ListTag(CompoundTag.class, Collections.singletonList(new CompoundTag(itemNbt))));
        clipboard.setBlock(new Vector(0, 0, 0), new BaseBlock(Material.WOOD.getId(), 0));    // (1299, 80, 1300) outside clear region
        clipboard.setBlock(new Vector(1, 0, 0), new BaseBlock(Material.CHEST.getId(), 3, new CompoundTag(chestNbt))); // (1300, 80, 1300) inside clear region
        clipboard.setBlock(new Vector(1, 1, 0), new BaseBlock(Material.STONE.getId(), 0));   // (1300, 81, 1300) inside clear region

        FastArenaPaster.pasteToWorldServer(world.worldServer, world::getOrCreateChunk, clipboard,
                1299, 80, 1300, 4, 2, 4, 80, 81);

        // Also put a block in chunk (82, 81) -> world X: 1312..1327 so that entire section becomes empty when cleared
        CuboidClipboard secondChunk = new CuboidClipboard(new Vector(1, 1, 1));
        secondChunk.setBlock(new Vector(0, 0, 0), new BaseBlock(Material.STONE.getId(), 0));
        FastArenaPaster.pasteToWorldServer(world.worldServer, world::getOrCreateChunk, secondChunk,
                1312, 96, 1300, 1, 1, 1, 96, 96);

        // Attach a mock viewer to the chest inside bounds
        TileEntityChest chest = (TileEntityChest) world.getTileEntity(1300, 80, 1300);
        assertNotNull(chest);
        assertNotNull(chest.getItem(0));
        HumanEntity viewer = mock(HumanEntity.class);
        chest.transaction.add(viewer);

        CraftWorld craftWorld = mock(CraftWorld.class);
        when(craftWorld.getHandle()).thenReturn(world.worldServer);
        when(craftWorld.getMaxHeight()).thenReturn(256);

        CraftChunk borderCraftChunk = mock(CraftChunk.class);
        when(borderCraftChunk.getHandle()).thenReturn(world.getChunkIfLoaded(81, 81));
        Item droppedInside = mock(Item.class);
        when(droppedInside.getLocation()).thenReturn(new Location(craftWorld, 1300.5, 80.5, 1300.5));
        Item droppedOutside = mock(Item.class);
        when(droppedOutside.getLocation()).thenReturn(new Location(craftWorld, 1299.5, 80.5, 1300.5));
        Player adminInside = mock(Player.class);
        when(adminInside.getLocation()).thenReturn(new Location(craftWorld, 1301.5, 85.0, 1300.5));
        when(borderCraftChunk.getEntities()).thenReturn(new Entity[] { droppedInside, droppedOutside, adminInside });

        CraftChunk fullClearCraftChunk = mock(CraftChunk.class);
        when(fullClearCraftChunk.getHandle()).thenReturn(world.getChunkIfLoaded(82, 81));
        when(fullClearCraftChunk.getEntities()).thenReturn(new Entity[0]);

        when(craftWorld.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);
        when(craftWorld.loadChunk(anyInt(), anyInt(), eq(false))).thenReturn(false);
        when(craftWorld.isChunkLoaded(81, 81)).thenReturn(true);
        when(craftWorld.getChunkAt(81, 81)).thenReturn(borderCraftChunk);
        when(craftWorld.isChunkLoaded(82, 81)).thenReturn(true);
        when(craftWorld.getChunkAt(82, 81)).thenReturn(fullClearCraftChunk);

        FastArenaPaster.clearRegion(craftWorld, new Vector(1300, 0, 1300), new Vector(1320, 255, 1320));

        // Inside bounds cleared, outside neighbor untouched
        assertEquals(Blocks.AIR, world.getBlockData(1300, 80, 1300).getBlock());
        assertEquals(Blocks.AIR, world.getBlockData(1300, 81, 1300).getBlock());
        assertEquals(Blocks.PLANKS, world.getBlockData(1299, 80, 1300).getBlock());
        assertNull(world.getTileEntity(1300, 80, 1300));
        assertNull(chest.getItem(0));
        verify(viewer).closeInventory();

        // Section 6 of chunk (82, 81) became empty and was freed to null
        assertNull(world.getChunkIfLoaded(82, 81).getSections()[6]);

        // Entities handled accurately
        verify(droppedInside).remove();
        verify(droppedOutside, never()).remove();
        verify(adminInside, never()).remove();
    }

    private static final class FakeNmsWorld {
        final WorldServer worldServer;
        final PlayerChunkMap playerChunkMap;
        final Map<Long, Chunk> chunks = new HashMap<>();

        FakeNmsWorld() {
            worldServer = mock(WorldServer.class);
            playerChunkMap = mock(PlayerChunkMap.class);
            WorldProvider provider = mock(WorldProvider.class);
            when(provider.o()).thenReturn(false); // Overworld: has sky light

            ChunkProviderServer chunkProvider = mock(ChunkProviderServer.class);
            when(chunkProvider.getChunkIfLoaded(anyInt(), anyInt())).thenAnswer(inv -> {
                int cx = (Integer) inv.getArguments()[0];
                int cz = (Integer) inv.getArguments()[1];
                return chunks.get(LongHash.toLong(cx, cz));
            });

            worldServer.worldProvider = provider;
            worldServer.chunkProviderServer = chunkProvider;
            when(worldServer.getPlayerChunkMap()).thenReturn(playerChunkMap);
            when(worldServer.getWorld()).thenReturn(mock(CraftWorld.class));
            doNothing().when(worldServer).n(any(BlockPosition.class));
            doAnswer(inv -> {
                BlockPosition pos = (BlockPosition) inv.getArguments()[0];
                Chunk chunk = chunks.get(LongHash.toLong(pos.getX() >> 4, pos.getZ() >> 4));
                if (chunk != null) {
                    chunk.tileEntities.remove(pos);
                }
                return null;
            }).when(worldServer).t(any(BlockPosition.class));
        }

        Chunk getOrCreateChunk(int cx, int cz) {
            return chunks.computeIfAbsent(LongHash.toLong(cx, cz), key -> {
                Chunk chunk = new Chunk(worldServer, cx, cz);
                try {
                    Field loadedField = Chunk.class.getDeclaredField("h");
                    loadedField.setAccessible(true);
                    loadedField.setBoolean(chunk, true);
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
                return chunk;
            });
        }

        Chunk getChunkIfLoaded(int cx, int cz) {
            return chunks.get(LongHash.toLong(cx, cz));
        }

        IBlockData getBlockData(int x, int y, int z) {
            Chunk chunk = getChunkIfLoaded(x >> 4, z >> 4);
            assertNotNull("Chunk not loaded for " + x + "," + z, chunk);
            ChunkSection section = chunk.getSections()[y >> 4];
            return section == null ? Blocks.AIR.getBlockData() : section.getType(x & 15, y & 15, z & 15);
        }

        TileEntity getTileEntity(int x, int y, int z) {
            Chunk chunk = getChunkIfLoaded(x >> 4, z >> 4);
            assertNotNull(chunk);
            return chunk.tileEntities.get(new BlockPosition(x, y, z));
        }

        int getSkyLight(int x, int y, int z) {
            Chunk chunk = getChunkIfLoaded(x >> 4, z >> 4);
            assertNotNull(chunk);
            ChunkSection section = chunk.getSections()[y >> 4];
            if (section == null) {
                return y >= chunk.b(x & 15, z & 15) ? 15 : 0;
            }
            return section.d(x & 15, y & 15, z & 15);
        }

        int getEmittedLight(int x, int y, int z) {
            Chunk chunk = getChunkIfLoaded(x >> 4, z >> 4);
            assertNotNull(chunk);
            ChunkSection section = chunk.getSections()[y >> 4];
            return section == null ? 0 : section.e(x & 15, y & 15, z & 15);
        }
    }
}
