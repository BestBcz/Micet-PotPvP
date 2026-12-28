package eu.revils.revilspvp.kt.util;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.protocol.InventoryAdapter;
import eu.revils.revilspvp.kt.protocol.PingAdapter;
import java.util.List;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import eu.bcz.micetpvp.event.npc.PacketPlayerNpc;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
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

    private PlayerUtils() {}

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

        // R4 used the server's furthest viewable block, one chunk inside the view distance.
        double radius = MinecraftServer.getServer().getPlayerList().d();
        Set<Player> viewers = new HashSet<>();
        var packets = PacketEvents.getAPI().getPlayerManager();
        for (Entity nearby : player.getNearbyEntities(radius, radius, radius)) {
            if (!(nearby instanceof Player viewer) || viewer.getUniqueId().equals(player.getUniqueId())
                    || !viewer.canSee(player) || !PacketPlayerNpc.isReadyForPackets(viewer)) continue;
            packets.sendPacket(viewer, spawn(handle, entityId, start, false));
            if (fireId != null) packets.sendPacket(viewer, spawn(handle, fireId, start, true));
            packets.sendPacket(viewer, new WrapperPlayServerEntityStatus(entityId, 3));
            viewers.add(viewer);
        }
        animateFakeDeathEntity(start, entityId, fireId, velocity, handle.onGround, viewers);
        if (hideAfter && !viewers.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
                for (Player target : viewers) {
                    if (target.isOnline()) packets.sendPacket(target, fireId == null
                            ? new WrapperPlayServerDestroyEntities(entityId)
                            : new WrapperPlayServerDestroyEntities(entityId, fireId));
                }
            }, DEATH_ENTITY_LIFETIME_TICKS);
        }
    }

    private static WrapperPlayServerSpawnPlayer spawn(EntityPlayer handle, int id, Location start, boolean fire) {
        // Never mutate the real player's watcher. Only the invisible overlay carries fire.
        int flags = handle.getDataWatcher().getByte(0);
        flags = fire ? flags | ENTITY_FLAG_ON_FIRE | ENTITY_FLAG_INVISIBLE : flags & ~ENTITY_FLAG_ON_FIRE;
        return new WrapperPlayServerSpawnPlayer(id, handle.getUniqueID(),
                new Vector3d(start.getX(), start.getY(), start.getZ()), start.getYaw(), start.getPitch(),
                List.of(new EntityData<>(0, EntityDataTypes.BYTE, (byte) flags),
                        new EntityData<>(6, EntityDataTypes.FLOAT, fire ? 20F : 0F),
                        new EntityData<>(10, EntityDataTypes.BYTE, handle.getDataWatcher().getByte(10))));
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
        float yaw = start.getYaw();
        float pitch = start.getPitch();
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
                // R4 travel e(strafe, forward) is g in R3. R3 e handles fall damage.
                physics.g(0F, 0F);
                int dx = packetPosition(physics.locX) - x;
                int dy = packetPosition(physics.locY) - y;
                int dz = packetPosition(physics.locZ) - z;
                x += dx;
                y += dy;
                z += dz;
                for (Player viewer : viewers) {
                    if (!viewer.isOnline()) continue;
                    PacketPlayerNpc.sendPacket(viewer, movement(entityId, dx, dy, dz));
                    if (fireId != null) PacketPlayerNpc.sendPacket(viewer, movement(fireId, dx, dy, dz));
                }
            }

            private PacketWrapper<?> movement(int id, int dx, int dy, int dz) {
                if (fitsRelativeMove(dx) && fitsRelativeMove(dy) && fitsRelativeMove(dz)) {
                    return new WrapperPlayServerEntityRelativeMoveAndRotation(id,
                            dx / 32D, dy / 32D, dz / 32D, yaw, pitch, physics.onGround);
                }
                return new WrapperPlayServerEntityTeleport(id, new Vector3d(x / 32D, y / 32D, z / 32D),
                        yaw, pitch, physics.onGround);
            }
        }.runTaskTimer(MicetPvP.getInstance(), 1L, 1L);
    }

    /** This entity is never added to the world. */
    private static final class CorpsePhysicsEntity extends EntityZombie {
        CorpsePhysicsEntity(net.minecraft.server.v1_8_R3.World world) {
            super(world);
        }

        @Override public void makeSound(String sound, float volume, float pitch) {}
        @Override public boolean damageEntity(DamageSource source, float amount) { return false; }
    }

    private static int packetPosition(double value) { return (int) Math.floor(value * 32.0); }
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
