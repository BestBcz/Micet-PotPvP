package eu.revils.revilspvp.kt.util;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.protocol.InventoryAdapter;
import eu.revils.revilspvp.kt.protocol.PingAdapter;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.v1_7_R4.*;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

public final class PlayerUtils {
    private static final int DEATH_MOVEMENT_TICKS = 18;
    private static final long DEATH_ENTITY_LIFETIME_TICKS = 20L;
    private static final double MIN_MOTION = 0.003;
    private static final double FALLBACK_HORIZONTAL_MOTION = 0.35;
    private static final double FALLBACK_VERTICAL_MOTION = 0.18;
    private static final double MAX_PACKET_VELOCITY = 3.9;
    private static final double CORPSE_VELOCITY_SCALE = 0.5;
    private static final int ENTITY_FLAG_ON_FIRE = 0x01;
    private static final int ENTITY_FLAG_INVISIBLE = 0x20;

    private static final Field STATUS_ID = field(PacketPlayOutEntityStatus.class, "a");
    private static final Field STATUS = field(PacketPlayOutEntityStatus.class, "b");
    private static final Field SPAWN_ID = field(PacketPlayOutNamedEntitySpawn.class, "a");
    private static final Field SPAWN_X = field(PacketPlayOutNamedEntitySpawn.class, "c");
    private static final Field SPAWN_Y = field(PacketPlayOutNamedEntitySpawn.class, "d");
    private static final Field SPAWN_Z = field(PacketPlayOutNamedEntitySpawn.class, "e");
    private static final Field SPAWN_ITEM = field(PacketPlayOutNamedEntitySpawn.class, "h");
    private static final Field SPAWN_METADATA = field(PacketPlayOutNamedEntitySpawn.class, "i");

    private PlayerUtils() {}

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static void resetInventory(Player player) {
        resetInventory(player, null);
    }

    public static void resetInventory(Player player, GameMode mode) {
        player.setHealth(player.getMaxHealth());
        player.setFallDistance(0F);
        player.setFoodLevel(20);
        player.setSaturation(10F);
        player.setLevel(0);
        player.setExp(0F);
        if (!player.hasMetadata("modmode")) {
            player.getInventory().clear();
            player.getInventory().setArmorContents(null);
        }
        player.setFireTicks(0);
        for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
        if (mode != null && player.getGameMode() != mode) player.setGameMode(mode);
    }

    public static Player getDamageSource(Entity damager) {
        if (damager instanceof Player) return (Player) damager;
        if (damager instanceof Projectile) {
            Object shooter = ((Projectile) damager).getShooter();
            if (shooter instanceof Player) return (Player) shooter;
        }
        return null;
    }

    public static boolean hasOpenInventory(Player player) {
        return hasOwnInventoryOpen(player) || hasOtherInventoryOpen(player);
    }

    public static boolean hasOwnInventoryOpen(Player player) {
        return InventoryAdapter.getCurrentlyOpen().contains(player.getUniqueId());
    }

    public static boolean hasOtherInventoryOpen(Player player) {
        if (player instanceof CraftPlayer) return ((CraftPlayer) player).getHandle().activeContainer.windowId != 0;
        Reflections reflection = Reflections.INSTANCE;
        Object container = reflection.getFieldValue(reflection.getHandle(player), "activeContainer");
        return (int) reflection.getFieldValue(container, "windowId") != 0;
    }

    public static int getPing(Player player) {
        if (player instanceof CraftPlayer) return ((CraftPlayer) player).getHandle().ping;
        Reflections reflection = Reflections.INSTANCE;
        return (int) reflection.getFieldValue(reflection.getHandle(player), "ping");
    }

    public static boolean isLagging(Player player) {
        Integer reply = PingAdapter.getLastReply().get(player.getUniqueId());
        return reply == null || MinecraftServer.currentTick - reply > 40;
    }

    public static void animateDeath(Player player, boolean hideAfter) {
        animateDeath(player, hideAfter, player.getLastDamageCause());
    }

    public static void animateDeath(Player player, boolean hideAfter, EntityDamageEvent damageEvent) {
        animateDeath(player, hideAfter, damageEvent, null);
    }

    public static void animateDeath(Player player, boolean hideAfter, EntityDamageEvent damageEvent, Vector lethalVelocity) {
        int entityId = EntityUtils.fakeEntityId();
        EntityPlayer handle = ((CraftPlayer) player).getHandle();
        Vector velocity = lethalVelocity == null ? deathAnimationVelocity(player, handle, damageEvent)
                : clampPacketVelocity(lethalVelocity.clone());
        velocity.multiply(CORPSE_VELOCITY_SCALE);
        Location start = player.getLocation().clone();
        Integer fireId = player.getFireTicks() > 0 || handle.isBurning() ? EntityUtils.fakeEntityId() : null;

        try {
            PacketPlayOutNamedEntitySpawn corpse = spawn(handle, entityId, null);
            PacketPlayOutNamedEntitySpawn fire = fireId == null ? null : spawn(handle, fireId, start);
            PacketPlayOutEntityStatus status = new PacketPlayOutEntityStatus();
            STATUS_ID.setInt(status, entityId);
            STATUS.setByte(status, (byte) 3);

            double radius = MinecraftServer.getServer().getPlayerList().d();
            Set<Player> viewers = new HashSet<>();
            for (Entity nearby : player.getNearbyEntities(radius, radius, radius)) {
                if (!(nearby instanceof Player) || nearby.getUniqueId().equals(player.getUniqueId())) continue;
                PlayerConnection connection = ((CraftPlayer) nearby).getHandle().playerConnection;
                connection.sendPacket(corpse);
                if (fire != null) connection.sendPacket(fire);
                connection.sendPacket(status);
                viewers.add((Player) nearby);
            }

            // One NMS entity drives both visuals. A velocity packet would apply motion twice.
            animateFakeDeathEntity(start, entityId, fireId, velocity, handle.onGround, viewers);
            if (hideAfter) {
                Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
                    Packet destroy = fireId == null ? new PacketPlayOutEntityDestroy(entityId)
                            : new PacketPlayOutEntityDestroy(entityId, fireId);
                    for (Player target : viewers) {
                        if (target.isOnline()) ((CraftPlayer) target).getHandle().playerConnection.sendPacket(destroy);
                    }
                }, DEATH_ENTITY_LIFETIME_TICKS);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static PacketPlayOutNamedEntitySpawn spawn(EntityPlayer handle, int id, Location fireOrigin)
            throws IllegalAccessException {
        PacketPlayOutNamedEntitySpawn packet = new PacketPlayOutNamedEntitySpawn(handle);
        SPAWN_ID.setInt(packet, id);
        // Never display the real player's held item on either visual.
        SPAWN_ITEM.setInt(packet, 0);
        DataWatcher watcher = (DataWatcher) SPAWN_METADATA.get(packet);
        int flags = watcher.getByte(0);
        if (fireOrigin == null) {
            flags &= ~ENTITY_FLAG_ON_FIRE;
        } else {
            // An invisible second player carries only the fire at the same quantised position.
            SPAWN_X.setInt(packet, packetPosition(fireOrigin.getX()));
            SPAWN_Y.setInt(packet, packetPosition(fireOrigin.getY()));
            SPAWN_Z.setInt(packet, packetPosition(fireOrigin.getZ()));
            flags |= ENTITY_FLAG_ON_FIRE | ENTITY_FLAG_INVISIBLE;
        }
        watcher.watch(0, (byte) flags);
        return packet;
    }

    private static Vector deathAnimationVelocity(Player player, EntityPlayer handle, EntityDamageEvent event) {
        Vector nms = new Vector(handle.motX, handle.motY, handle.motZ);
        if (isMoving(nms)) return clampPacketVelocity(nms);
        Vector bukkit = player.getVelocity();
        if (isMoving(bukkit)) return clampPacketVelocity(bukkit.clone());
        if (!(event instanceof EntityDamageByEntityEvent)) return nms;

        Entity damager = ((EntityDamageByEntityEvent) event).getDamager();
        Vector direction = damager instanceof Projectile ? damager.getVelocity().clone()
                : player.getLocation().toVector().subtract(damager.getLocation().toVector());
        direction.setY(0);
        if (direction.lengthSquared() < MIN_MOTION * MIN_MOTION) return nms;
        return clampPacketVelocity(direction.normalize().multiply(FALLBACK_HORIZONTAL_MOTION).setY(FALLBACK_VERTICAL_MOTION));
    }

    private static void animateFakeDeathEntity(Location start, int entityId, Integer fireId, Vector velocity,
                                               boolean onGround, Set<Player> viewers) {
        if (viewers.isEmpty() || !(start.getWorld() instanceof CraftWorld)) return;
        byte yaw = angleToByte(start.getYaw());
        byte pitch = angleToByte(start.getPitch());
        CorpsePhysicsEntity physics = new CorpsePhysicsEntity(((CraftWorld) start.getWorld()).getHandle());
        physics.setLocation(start.getX(), start.getY(), start.getZ(), start.getYaw(), start.getPitch());
        physics.motX = velocity.getX();
        physics.motY = velocity.getY();
        physics.motZ = velocity.getZ();
        physics.onGround = onGround;

        new BukkitRunnable() {
            private int ticks;
            private int x = packetPosition(start.getX());
            private int y = packetPosition(start.getY());
            private int z = packetPosition(start.getZ());

            @Override
            public void run() {
                if (ticks++ >= DEATH_MOVEMENT_TICKS || viewers.stream().noneMatch(Player::isOnline)) {
                    cancel();
                    return;
                }
                // EntityLiving supplies gravity, fluids, ladders, collision and block friction.
                physics.e(0F, 0F);
                int dx = packetPosition(physics.locX) - x;
                int dy = packetPosition(physics.locY) - y;
                int dz = packetPosition(physics.locZ) - z;
                x += dx;
                y += dy;
                z += dz;
                Packet corpse = movement(entityId, dx, dy, dz);
                Packet fire = fireId == null ? null : movement(fireId, dx, dy, dz);
                for (Player viewer : viewers) {
                    if (!viewer.isOnline()) continue;
                    PlayerConnection connection = ((CraftPlayer) viewer).getHandle().playerConnection;
                    connection.sendPacket(corpse);
                    if (fire != null) connection.sendPacket(fire);
                }
            }

            private Packet movement(int id, int dx, int dy, int dz) {
                if (fitsRelativeMove(dx) && fitsRelativeMove(dy) && fitsRelativeMove(dz)) {
                    return new PacketPlayOutRelEntityMoveLook(id, (byte) dx, (byte) dy, (byte) dz, yaw, pitch, physics.onGround);
                }
                return new PacketPlayOutEntityTeleport(id, x, y, z, yaw, pitch, physics.onGround);
            }
        }.runTaskTimer(MicetPvP.getInstance(), 1L, 1L);
    }

    /** This entity is never added to the world. */
    private static final class CorpsePhysicsEntity extends EntityZombie {
        CorpsePhysicsEntity(net.minecraft.server.v1_7_R4.World world) {
            super(world);
        }

        @Override public void makeSound(String sound, float volume, float pitch) {}
        @Override public boolean damageEntity(DamageSource source, float amount) { return false; }
    }

    private static int packetPosition(double value) { return (int) Math.floor(value * 32.0); }
    private static byte angleToByte(float angle) { return (byte) Math.floor(angle * 256F / 360F); }
    private static boolean fitsRelativeMove(int delta) { return delta >= Byte.MIN_VALUE && delta <= Byte.MAX_VALUE; }

    private static boolean isMoving(Vector v) {
        return Math.abs(v.getX()) > MIN_MOTION || Math.abs(v.getY()) > MIN_MOTION || Math.abs(v.getZ()) > MIN_MOTION;
    }

    private static Vector clampPacketVelocity(Vector v) {
        return v.setX(clamp(v.getX())).setY(clamp(v.getY())).setZ(clamp(v.getZ()));
    }

    private static double clamp(double value) {
        return Math.max(-MAX_PACKET_VELOCITY, Math.min(MAX_PACKET_VELOCITY, value));
    }
}
