package eu.bcz.micetpvp.leaderboard;

import com.comphenix.protocol.ProtocolLibrary;
import net.minecraft.server.v1_7_R4.DataWatcher;
import net.minecraft.server.v1_7_R4.Entity;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.MathHelper;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutSpawnEntityLiving;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Self-managed, WitherSkull-free click hitboxes and billboard raycast math for
 * rotating leaderboard holograms across 1.7 (protocol <= 5) and 1.8+ (protocol >= 47).
 */
final class RotatingBoardHitbox {

    static final int PROTOCOL_1_8 = 47;
    static final int TYPE_ARMOR_STAND_1_8 = 30;
    static final int TYPE_SLIME = 55;
    static final byte FLAG_INVISIBLE = 0x20;
    static final byte LEGACY_SLIME_SIZE = 2;

    static final double BILLBOARD_HALF_WIDTH = 1.8D;
    static final double BILLBOARD_VERTICAL_PADDING = 0.25D;
    static final double MAX_RAYCAST_DISTANCE = 6.0D;

    private static final double ARMOR_STAND_HEIGHT = 1.975D;
    private static final double ARMOR_STAND_SPREAD = 0.48D;
    private static final double SLIME_STEP_HEIGHT = 1.1D;
    private static final double OCCLUSION_STEP = 0.25D;

    private static final AtomicInteger FALLBACK_ENTITY_IDS = new AtomicInteger(1_500_000_000);
    private static final Field ENTITY_COUNT_FIELD = findField(Entity.class, "entityCount");
    private static final Field SPAWN_ID = requireField(PacketPlayOutSpawnEntityLiving.class, "a");
    private static final Field SPAWN_TYPE = requireField(PacketPlayOutSpawnEntityLiving.class, "b");
    private static final Field SPAWN_X = requireField(PacketPlayOutSpawnEntityLiving.class, "c");
    private static final Field SPAWN_Y = requireField(PacketPlayOutSpawnEntityLiving.class, "d");
    private static final Field SPAWN_Z = requireField(PacketPlayOutSpawnEntityLiving.class, "e");
    private static final Field SPAWN_DATA_WATCHER = requireField(PacketPlayOutSpawnEntityLiving.class, "l");

    private final Location topLocation;
    private final double height;
    private final List<HitboxSlot> legacySlimeSlots;
    private final List<HitboxSlot> modernArmorStandSlots;
    private final int[] legacyEntityIds;
    private final int[] modernEntityIds;
    private final List<Integer> allEntityIds;

    RotatingBoardHitbox(Location topLocation, double height) {
        this.topLocation = topLocation.clone();
        this.height = Math.max(0.5D, height);

        double cx = topLocation.getX();
        double topY = topLocation.getY();
        double bottomY = topY - this.height;
        double cz = topLocation.getZ();

        this.legacySlimeSlots = buildLegacySlimeSlots(cx, bottomY, topY, cz);
        this.modernArmorStandSlots = buildModernArmorStandSlots(cx, bottomY, topY, cz);

        this.legacyEntityIds = extractIds(legacySlimeSlots);
        this.modernEntityIds = extractIds(modernArmorStandSlots);

        List<Integer> combined = new ArrayList<>(legacyEntityIds.length + modernEntityIds.length);
        for (int id : legacyEntityIds) {
            combined.add(id);
        }
        for (int id : modernEntityIds) {
            combined.add(id);
        }
        this.allEntityIds = Collections.unmodifiableList(combined);
    }

    List<Integer> getAllEntityIds() {
        return allEntityIds;
    }

    double getHeight() {
        return height;
    }

    int[] spawnFor(Player viewer, BiConsumer<Player, Packet> sender) {
        boolean modern = isModernClient(viewer);
        List<HitboxSlot> slots = modern ? modernArmorStandSlots : legacySlimeSlots;
        for (HitboxSlot slot : slots) {
            PacketPlayOutSpawnEntityLiving packet = modern
                    ? createModernArmorStandPacket(slot)
                    : createLegacySlimePacket(slot);
            sender.accept(viewer, packet);
        }
        return modern ? modernEntityIds : legacyEntityIds;
    }

    void destroyFor(Player viewer, int[] entityIds, BiConsumer<Player, Packet> sender) {
        if (entityIds == null || entityIds.length == 0) {
            return;
        }
        sender.accept(viewer, new PacketPlayOutEntityDestroy(entityIds));
    }

    /**
     * Intersects the player's view ray against a vertical billboard panel centered
     * at the hologram and facing the player horizontally.
     *
     * @return distance along the ray to the hit point, or {@code -1.0} on miss / occlusion.
     */
    double intersectBillboard(Location eyeLocation, double maxDistance) {
        if (eyeLocation == null || eyeLocation.getWorld() == null
                || topLocation.getWorld() == null
                || !eyeLocation.getWorld().equals(topLocation.getWorld())) {
            return -1.0D;
        }

        Vector dir = eyeLocation.getDirection();
        if (dir == null || dir.lengthSquared() < 1.0e-8D) {
            return -1.0D;
        }
        dir = dir.clone().normalize();

        double ex = eyeLocation.getX();
        double ey = eyeLocation.getY();
        double ez = eyeLocation.getZ();

        double bx = topLocation.getX();
        double topY = topLocation.getY();
        double cz = topLocation.getZ();

        double minY = topY - height - BILLBOARD_VERTICAL_PADDING;
        double maxY = topY + BILLBOARD_VERTICAL_PADDING;

        double hx = ex - bx;
        double hz = ez - cz;
        double hLen = Math.hypot(hx, hz);

        double nx;
        double nz;
        if (hLen < 1.0e-4D) {
            double dirHoriz = Math.hypot(dir.getX(), dir.getZ());
            if (dirHoriz < 1.0e-4D) {
                return (ey >= minY && ey <= maxY) ? 0.0D : -1.0D;
            }
            nx = -dir.getX() / dirHoriz;
            nz = -dir.getZ() / dirHoriz;
        } else {
            nx = hx / hLen;
            nz = hz / hLen;
        }

        double denom = dir.getX() * nx + dir.getZ() * nz;
        if (denom >= -1.0e-4D) {
            return -1.0D;
        }

        double t = -hLen / denom;
        if (t < 0.0D || t > maxDistance) {
            return -1.0D;
        }

        double hitX = ex + t * dir.getX();
        double hitY = ey + t * dir.getY();
        double hitZ = ez + t * dir.getZ();

        if (hitY < minY || hitY > maxY) {
            return -1.0D;
        }

        double dx = hitX - bx;
        double dz = hitZ - cz;
        if ((dx * dx + dz * dz) > (BILLBOARD_HALF_WIDTH * BILLBOARD_HALF_WIDTH)) {
            return -1.0D;
        }

        if (isOccluded(eyeLocation.getWorld(), ex, ey, ez, dir, t)) {
            return -1.0D;
        }

        return t;
    }

    private static boolean isOccluded(World world, double ex, double ey, double ez, Vector dir, double hitDistance) {
        if (world == null || hitDistance <= 0.4D) {
            return false;
        }
        double limit = hitDistance - 0.3D;
        for (double s = OCCLUSION_STEP; s < limit; s += OCCLUSION_STEP) {
            int bx = MathHelper.floor(ex + dir.getX() * s);
            int by = MathHelper.floor(ey + dir.getY() * s);
            int bz = MathHelper.floor(ez + dir.getZ() * s);
            Block block = world.getBlockAt(bx, by, bz);
            if (block != null && block.getType().isSolid()) {
                return true;
            }
        }
        return false;
    }

    static boolean isModernClient(Player viewer) {
        return resolveProtocolVersion(viewer) >= PROTOCOL_1_8;
    }

    static int resolveProtocolVersion(Player viewer) {
        if (viewer instanceof CraftPlayer) {
            EntityPlayer handle = ((CraftPlayer) viewer).getHandle();
            if (handle != null && handle.playerConnection != null && handle.playerConnection.networkManager != null) {
                return handle.playerConnection.networkManager.getVersion();
            }
        }
        try {
            return ProtocolLibrary.getProtocolManager().getProtocolVersion(viewer);
        } catch (Throwable ignored) {
            return 5;
        }
    }

    static void sendPacket(Player player, Packet packet) {
        if (!(player instanceof CraftPlayer)) {
            return;
        }
        EntityPlayer handle = ((CraftPlayer) player).getHandle();
        if (handle != null && handle.playerConnection != null) {
            handle.playerConnection.sendPacket(packet);
        }
    }

    static PacketPlayOutSpawnEntityLiving createModernArmorStandPacket(HitboxSlot slot) {
        DataWatcher watcher = new DataWatcher((Entity) null);
        watcher.a(0, FLAG_INVISIBLE);
        watcher.a(6, 20.0F);
        // Do not populate index 10 (1.8 ArmorStand flags Byte): on 1.7.10 cores,
        // HolographicDisplays' ProtocolLib hook reads index 10 as a 1.7 CustomName String
        // on every SPAWN_ENTITY_LIVING packet and throws ClassCastException on a Byte.
        // FLAG_INVISIBLE (0x20) already hides the entire ArmorStand including its base plate.
        return buildSpawnLivingPacket(slot.entityId, TYPE_ARMOR_STAND_1_8, slot.x, slot.y, slot.z, watcher);
    }

    static PacketPlayOutSpawnEntityLiving createLegacySlimePacket(HitboxSlot slot) {
        DataWatcher watcher = new DataWatcher((Entity) null);
        watcher.a(0, FLAG_INVISIBLE);
        watcher.a(6, 20.0F);
        watcher.a(16, LEGACY_SLIME_SIZE);
        return buildSpawnLivingPacket(slot.entityId, TYPE_SLIME, slot.x, slot.y, slot.z, watcher);
    }

    private static PacketPlayOutSpawnEntityLiving buildSpawnLivingPacket(int entityId, int entityType,
                                                                       double x, double y, double z,
                                                                       DataWatcher watcher) {
        PacketPlayOutSpawnEntityLiving packet = new PacketPlayOutSpawnEntityLiving();
        try {
            SPAWN_ID.setInt(packet, entityId);
            SPAWN_TYPE.setInt(packet, entityType);
            SPAWN_X.setInt(packet, MathHelper.floor(x * 32.0D));
            SPAWN_Y.setInt(packet, MathHelper.floor(y * 32.0D));
            SPAWN_Z.setInt(packet, MathHelper.floor(z * 32.0D));
            SPAWN_DATA_WATCHER.set(packet, watcher);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to populate PacketPlayOutSpawnEntityLiving", e);
        }
        return packet;
    }

    private static List<HitboxSlot> buildLegacySlimeSlots(double cx, double bottomY, double topY, double cz) {
        List<HitboxSlot> slots = new ArrayList<>();
        double span = Math.max(0.5D, topY - bottomY);
        int count = Math.max(1, (int) Math.ceil(span / SLIME_STEP_HEIGHT));
        if (count == 1) {
            slots.add(new HitboxSlot(nextEntityId(), cx, bottomY, cz));
            return slots;
        }
        double maxStartY = Math.max(bottomY, topY - 1.2D);
        double step = (maxStartY - bottomY) / (count - 1);
        for (int i = 0; i < count; i++) {
            slots.add(new HitboxSlot(nextEntityId(), cx, bottomY + step * i, cz));
        }
        return slots;
    }

    private static List<HitboxSlot> buildModernArmorStandSlots(double cx, double bottomY, double topY, double cz) {
        List<Double> layerYs = new ArrayList<>();
        double span = Math.max(0.5D, topY - bottomY);
        if (span <= ARMOR_STAND_HEIGHT + 0.15D) {
            layerYs.add(bottomY);
        } else {
            int layers = Math.max(2, (int) Math.ceil(span / 1.75D));
            double topLayerY = Math.max(bottomY, topY - ARMOR_STAND_HEIGHT);
            double step = (topLayerY - bottomY) / (layers - 1);
            for (int i = 0; i < layers; i++) {
                layerYs.add(bottomY + step * i);
            }
        }

        double[][] offsets = {
                { 0.0D, 0.0D },
                { ARMOR_STAND_SPREAD, 0.0D },
                { -ARMOR_STAND_SPREAD, 0.0D },
                { 0.0D, ARMOR_STAND_SPREAD },
                { 0.0D, -ARMOR_STAND_SPREAD }
        };

        List<HitboxSlot> slots = new ArrayList<>(layerYs.size() * offsets.length);
        for (double y : layerYs) {
            for (double[] offset : offsets) {
                slots.add(new HitboxSlot(nextEntityId(), cx + offset[0], y, cz + offset[1]));
            }
        }
        return slots;
    }

    private static int[] extractIds(List<HitboxSlot> slots) {
        int[] ids = new int[slots.size()];
        for (int i = 0; i < slots.size(); i++) {
            ids[i] = slots.get(i).entityId;
        }
        return ids;
    }

    private static int nextEntityId() {
        if (ENTITY_COUNT_FIELD != null) {
            synchronized (Entity.class) {
                try {
                    int current = ENTITY_COUNT_FIELD.getInt(null);
                    if (current <= 0) {
                        current = 1;
                    }
                    int next = current + 1;
                    if (next > 0) {
                        ENTITY_COUNT_FIELD.setInt(null, next);
                        return current;
                    }
                } catch (IllegalAccessException ignored) {
                }
            }
        }
        return FALLBACK_ENTITY_IDS.incrementAndGet();
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ignored) {
            return null;
        }
    }

    private static Field requireField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static final class HitboxSlot {
        final int entityId;
        final double x;
        final double y;
        final double z;

        HitboxSlot(int entityId, double x, double y, double z) {
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
