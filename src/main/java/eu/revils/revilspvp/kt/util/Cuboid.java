package eu.revils.revilspvp.kt.util;

import eu.bcz.micetpvp.MicetPvP;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import lombok.Getter;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.entity.Entity;

public final class Cuboid implements Iterable<Block>, Cloneable, ConfigurationSerializable {
    private final String worldName;
    @Getter private final int lowerX, lowerY, lowerZ;
    @Getter private final int upperX, upperY, upperZ;

    public Cuboid(Location location) {
        this(location, location);
    }

    public Cuboid(Location first, Location second) {
        this(first.getWorld(), first.getBlockX(), first.getBlockY(), first.getBlockZ(),
                second.getBlockX(), second.getBlockY(), second.getBlockZ());
        if (!first.getWorld().equals(second.getWorld())) {
            throw new IllegalArgumentException("Locations must be on the same world");
        }
    }

    public Cuboid(Cuboid other) {
        this(other.worldName, other.lowerX, other.lowerY, other.lowerZ, other.upperX, other.upperY, other.upperZ);
    }

    public Cuboid(World world, int x1, int y1, int z1, int x2, int y2, int z2) {
        this(world.getName(), x1, y1, z1, x2, y2, z2);
    }

    private Cuboid(String worldName, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.worldName = worldName;
        lowerX = Math.min(x1, x2);
        lowerY = Math.min(y1, y2);
        lowerZ = Math.min(z1, z2);
        upperX = Math.max(x1, x2);
        upperY = Math.max(y1, y2);
        upperZ = Math.max(z1, z2);
    }

    public Cuboid(Map<String, ?> map) {
        this((String) map.get("worldName"), (Integer) map.get("x1"), (Integer) map.get("y1"), (Integer) map.get("z1"),
                (Integer) map.get("x2"), (Integer) map.get("y2"), (Integer) map.get("z2"));
    }

    @Override
    public Map<String, Object> serialize() {
        Map<String, Object> map = new HashMap<>();
        map.put("worldName", worldName);
        map.put("x1", lowerX);
        map.put("y1", lowerY);
        map.put("z1", lowerZ);
        map.put("x2", upperX);
        map.put("y2", upperY);
        map.put("z2", upperZ);
        return map;
    }

    protected String getWorldName() { return worldName; }

    public World getWorld() {
        World world = MicetPvP.getInstance().getServer().getWorld(worldName);
        if (world == null) throw new IllegalStateException("World '" + worldName + "' is not loaded");
        return world;
    }

    public Location getLowerNE() { return new Location(getWorld(), lowerX, lowerY, lowerZ); }
    public Location getUpperSW() { return new Location(getWorld(), upperX, upperY, upperZ); }
    public int getSizeX() { return upperX - lowerX + 1; }
    public int getSizeY() { return upperY - lowerY + 1; }
    public int getSizeZ() { return upperZ - lowerZ + 1; }
    public int getVolume() { return getSizeX() * getSizeY() * getSizeZ(); }

    public Location getCenter() {
        return new Location(getWorld(), lowerX + getSizeX() / 2.0, lowerY + getSizeY() / 2.0, lowerZ + getSizeZ() / 2.0);
    }

    public List<Block> getBlocks() {
        List<Block> blocks = new ArrayList<>();
        forEach(blocks::add);
        return blocks;
    }

    public byte getAverageLightLevel() {
        long total = 0;
        int count = 0;
        for (Block block : this) {
            if (block.isEmpty()) {
                total += block.getLightLevel();
                count++;
            }
        }
        return count == 0 ? 0 : (byte) (total / count);
    }

    public List<Chunk> getChunks() {
        World world = getWorld();
        List<Chunk> chunks = new ArrayList<>();
        for (int x = lowerX >> 4; x <= upperX >> 4; x++) {
            for (int z = lowerZ >> 4; z <= upperZ >> 4; z++) {
                chunks.add(world.getChunkAt(x, z));
            }
        }
        return chunks;
    }

    public List<Block> getWalls() {
        World world = getWorld();
        List<Block> blocks = new ArrayList<>();
        for (int x = lowerX; x <= upperX; x++) {
            for (int y = lowerY; y <= upperY; y++) {
                blocks.add(world.getBlockAt(x, y, lowerZ));
                blocks.add(world.getBlockAt(x, y, upperZ));
            }
        }
        for (int y = lowerY; y <= upperY; y++) {
            for (int z = lowerZ; z <= upperZ; z++) {
                blocks.add(world.getBlockAt(lowerX, y, z));
                blocks.add(world.getBlockAt(upperX, y, z));
            }
        }
        return blocks;
    }

    public List<Block> getFaces() {
        World world = getWorld();
        List<Block> blocks = getWalls();
        for (int z = lowerZ; z <= upperZ; z++) {
            for (int x = lowerX; x <= upperX; x++) {
                blocks.add(world.getBlockAt(x, lowerY, z));
                blocks.add(world.getBlockAt(x, upperY, z));
            }
        }
        return blocks;
    }

    public Block[] corners() {
        World w = getWorld();
        return new Block[] {
                w.getBlockAt(lowerX, lowerY, lowerZ), w.getBlockAt(lowerX, lowerY, upperZ),
                w.getBlockAt(lowerX, upperY, lowerZ), w.getBlockAt(lowerX, upperY, upperZ),
                w.getBlockAt(upperX, lowerY, lowerZ), w.getBlockAt(upperX, lowerY, upperZ),
                w.getBlockAt(upperX, upperY, lowerZ), w.getBlockAt(upperX, upperY, upperZ)
        };
    }

    public Block[] minCorners() {
        Block[] result = new Block[4];
        Arrays.fill(result, getWorld().getBlockAt(lowerX, lowerY, lowerZ));
        return result;
    }

    // The arena format uses north/south for X and east/west for Z.
    public Cuboid expand(CuboidDirection dir, int amount) {
        switch (dir) {
            case NORTH: return new Cuboid(worldName, lowerX - amount, lowerY, lowerZ, upperX, upperY, upperZ);
            case SOUTH: return new Cuboid(worldName, lowerX, lowerY, lowerZ, upperX + amount, upperY, upperZ);
            case EAST: return new Cuboid(worldName, lowerX, lowerY, lowerZ - amount, upperX, upperY, upperZ);
            case WEST: return new Cuboid(worldName, lowerX, lowerY, lowerZ, upperX, upperY, upperZ + amount);
            case DOWN: return new Cuboid(worldName, lowerX, lowerY - amount, lowerZ, upperX, upperY, upperZ);
            case UP: return new Cuboid(worldName, lowerX, lowerY, lowerZ, upperX, upperY + amount, upperZ);
            default: throw new IllegalArgumentException("Invalid direction " + dir);
        }
    }

    public Cuboid shift(CuboidDirection dir, int amount) {
        return expand(dir, amount).expand(dir.opposite(), -amount);
    }

    public Cuboid outset(CuboidDirection dir, int amount) {
        switch (dir) {
            case HORIZONTAL: return grow(amount);
            case VERTICAL: return expand(CuboidDirection.DOWN, amount).expand(CuboidDirection.UP, amount);
            case BOTH: return grow(amount).outset(CuboidDirection.VERTICAL, amount);
            default: throw new IllegalArgumentException("Invalid direction " + dir);
        }
    }

    public Cuboid inset(CuboidDirection dir, int amount) {
        return outset(dir, -amount);
    }

    public boolean contains(int x, int y, int z) {
        return x >= lowerX && x <= upperX && y >= lowerY && y <= upperY && z >= lowerZ && z <= upperZ;
    }

    public boolean contains(Block block) { return contains(block.getLocation()); }
    public boolean contains(Entity entity) { return contains(entity.getLocation()); }

    public boolean contains(Location location) {
        return worldName.equals(location.getWorld().getName())
                && contains(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public Cuboid grow(int amount) {
        return expand(CuboidDirection.NORTH, amount).expand(CuboidDirection.SOUTH, amount)
                .expand(CuboidDirection.EAST, amount).expand(CuboidDirection.WEST, amount);
    }

    public Cuboid contract() {
        return contract(CuboidDirection.DOWN).contract(CuboidDirection.SOUTH).contract(CuboidDirection.EAST)
                .contract(CuboidDirection.UP).contract(CuboidDirection.NORTH).contract(CuboidDirection.WEST);
    }

    public Cuboid contract(CuboidDirection dir) {
        Cuboid face = getFace(dir.opposite());
        int removed = 0;
        while (removed < length(dir) - 1 && face.containsOnly(0)) {
            face = face.shift(dir, 1);
            removed++;
        }
        return expand(dir.opposite(), -removed);
    }

    private int length(CuboidDirection dir) {
        switch (dir) {
            case NORTH: case SOUTH: return getSizeX();
            case UP: case DOWN: return getSizeY();
            case EAST: case WEST: return getSizeZ();
            default: throw new IllegalArgumentException("Invalid direction " + dir);
        }
    }

    public Cuboid getFace(CuboidDirection dir) {
        return expand(dir.opposite(), 1 - length(dir));
    }

    public boolean containsOnly(int blockId) {
        for (Block block : this) {
            if (block.getTypeId() != blockId) return false;
        }
        return true;
    }

    public Cuboid getBoundingCuboid(Cuboid other) {
        if (other == null) return this;
        return new Cuboid(worldName, Math.min(lowerX, other.lowerX), Math.min(lowerY, other.lowerY),
                Math.min(lowerZ, other.lowerZ), Math.max(upperX, other.upperX), Math.max(upperY, other.upperY),
                Math.max(upperZ, other.upperZ));
    }

    public Block getRelativeBlock(int x, int y, int z) {
        return getRelativeBlock(getWorld(), x, y, z);
    }

    public Block getRelativeBlock(World world, int x, int y, int z) {
        return world.getBlockAt(lowerX + x, lowerY + y, lowerZ + z);
    }

    @Override
    public Iterator<Block> iterator() {
        return new CuboidIterator(getWorld(), lowerX, lowerY, lowerZ, upperX, upperY, upperZ);
    }

    @Override public Cuboid clone() { return new Cuboid(this); }

    @Override
    public String toString() {
        return "Cuboid: " + worldName + "," + lowerX + "," + lowerY + "," + lowerZ + "=>" + upperX + "," + upperY + "," + upperZ;
    }

    public enum CuboidDirection {
        NORTH, EAST, SOUTH, WEST, UP, DOWN, HORIZONTAL, VERTICAL, BOTH, UNKNOWN;

        public CuboidDirection opposite() {
            switch (this) {
                case NORTH: return SOUTH;
                case SOUTH: return NORTH;
                case EAST: return WEST;
                case WEST: return EAST;
                case UP: return DOWN;
                case DOWN: return UP;
                case HORIZONTAL: return VERTICAL;
                case VERTICAL: return HORIZONTAL;
                default: return this;
            }
        }
    }

    public final class CuboidIterator implements Iterator<Block> {
        private final World world;
        private final int baseX, baseY, baseZ, sizeX, sizeY, sizeZ;
        private int x, y, z;

        public CuboidIterator(World world, int x1, int y1, int z1, int x2, int y2, int z2) {
            this.world = world;
            baseX = Math.min(x1, x2);
            baseY = Math.min(y1, y2);
            baseZ = Math.min(z1, z2);
            sizeX = Math.abs(x2 - x1) + 1;
            sizeY = Math.abs(y2 - y1) + 1;
            sizeZ = Math.abs(z2 - z1) + 1;
        }

        @Override public boolean hasNext() { return x < sizeX && y < sizeY && z < sizeZ; }

        @Override
        public Block next() {
            if (!hasNext()) throw new NoSuchElementException();
            Block block = world.getBlockAt(baseX + x, baseY + y, baseZ + z);
            if (++x >= sizeX) {
                x = 0;
                if (++y >= sizeY) {
                    y = 0;
                    z++;
                }
            }
            return block;
        }
    }
}
