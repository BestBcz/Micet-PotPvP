package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.revils.revilspvp.kt.util.Cuboid;
import net.minecraft.server.v1_7_R4.EntityLargeFireball;
import net.minecraft.server.v1_7_R4.EntityTrackerEntry;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityVelocity;
import net.minecraft.server.v1_7_R4.WorldServer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Shared Minemen Club-style Fireball and auto-primed TNT combat physics used by
 * Fireball Fight, Emerald Rush, and SkyWars (TNT).
 */
public final class ExplosiveCombatHelper {

    private static final Map<UUID, TrackedExplosive> TRACKED = new ConcurrentHashMap<>();
    private static final double FIGHT_TNT_HOLOGRAM_OFFSET = 2.20D;

    private ExplosiveCombatHelper() {
    }

    public static final class ExplosiveProfile {
        public final double speed;
        public final float yield;
        public final double radius;
        public final double horizontalKnockback;
        public final double verticalKnockback;
        public final double selfDamage;
        public final double enemyDamage;
        public final int fuseTicks;

        public ExplosiveProfile(double speed, float yield, double radius,
                                double horizontalKnockback, double verticalKnockback,
                                double selfDamage, double enemyDamage, int fuseTicks) {
            this.speed = speed;
            this.yield = yield;
            this.radius = radius;
            this.horizontalKnockback = horizontalKnockback;
            this.verticalKnockback = verticalKnockback;
            this.selfDamage = selfDamage;
            this.enemyDamage = enemyDamage;
            this.fuseTicks = fuseTicks;
        }

        public static ExplosiveProfile fireball() {
            float y = ModeConfig.fireballYield();
            return new ExplosiveProfile(
                    ModeConfig.fireballSpeed(),
                    y,
                    Math.max(3.8D, y * 1.9D),
                    ModeConfig.fireballHorizontalKnockback(),
                    ModeConfig.fireballVerticalKnockback(),
                    ModeConfig.fireballSelfDamage(),
                    ModeConfig.fireballEnemyDamage(),
                    0
            );
        }

        public static ExplosiveProfile tnt(int fuseTicks) {
            float y = ModeConfig.fireballTntYield();
            return new ExplosiveProfile(
                    0.0D,
                    y,
                    Math.max(4.5D, y * 1.8D),
                    ModeConfig.fireballTntHorizontalKnockback(),
                    ModeConfig.fireballTntVerticalKnockback(),
                    ModeConfig.fireballTntSelfDamage(),
                    ModeConfig.fireballTntEnemyDamage(),
                    fuseTicks
            );
        }
    }

    public static final class TrackedExplosive {
        private final Match match;
        private final UUID shooterId;
        private final ExplosiveProfile profile;
        private final boolean fireball;
        private final Entity entity;
        private MatchHologramHelper.Handle hologram;
        private BukkitTask task;

        private TrackedExplosive(Match match, UUID shooterId, ExplosiveProfile profile, boolean fireball, Entity entity) {
            this.match = match;
            this.shooterId = shooterId;
            this.profile = profile;
            this.fireball = fireball;
            this.entity = entity;
        }

        public Match getMatch() {
            return match;
        }

        public UUID getShooterId() {
            return shooterId;
        }

        public boolean isFireball() {
            return fireball;
        }

        private void cleanup(boolean removeEntity) {
            if (task != null) {
                task.cancel();
                task = null;
            }
            if (hologram != null) {
                hologram.delete();
                hologram = null;
            }
            if (removeEntity && entity != null && !entity.isDead()) {
                entity.remove();
            }
        }
    }

    public static boolean isTracked(Entity entity) {
        return entity != null && TRACKED.containsKey(entity.getUniqueId());
    }

    public static TrackedExplosive getTracked(Entity entity) {
        return entity == null ? null : TRACKED.get(entity.getUniqueId());
    }

    public static boolean isOnFireballCooldown(Map<UUID, Long> cooldowns, UUID playerUuid, int cooldownTicks, long nowMillis) {
        if (cooldownTicks <= 0) {
            return false;
        }
        Long last = cooldowns.get(playerUuid);
        return last != null && (nowMillis - last) < cooldownTicks * 50L;
    }

    public static boolean launchFireball(Match match, Player shooter, Map<UUID, Long> cooldowns,
                                         int cooldownTicks, ExplosiveProfile profile) {
        return launchFireball(match, shooter, cooldowns, cooldownTicks, profile, shooter.getEyeLocation());
    }

    public static boolean launchFireball(Match match, Player shooter, Map<UUID, Long> cooldowns,
                                         int cooldownTicks, ExplosiveProfile profile, Location eye) {
        long now = System.currentTimeMillis();
        if (isOnFireballCooldown(cooldowns, shooter.getUniqueId(), cooldownTicks, now)) {
            return false;
        }

        ItemStack hand = shooter.getItemInHand();
        if (hand == null || hand.getType() != Material.FIREBALL) {
            return false;
        }

        Vector dir = eye.getDirection().normalize();
        Vector cruise = dir.clone().multiply(profile.speed);
        Location spawnLoc = eye.clone().add(dir.clone().multiply(0.8D));
        EntityLargeFireball handle;
        Fireball fireball;
        if (match.getFireballFightData() != null) {
            // World.spawn would start tracking with a null shooter. On 1.7 the spawn
            // packet then omits the three direction components needed by the client.
            handle = new EntityLargeFireball(((CraftWorld) spawnLoc.getWorld()).getHandle());
            handle.setPositionRotation(spawnLoc.getX(), spawnLoc.getY(), spawnLoc.getZ(),
                    spawnLoc.getYaw(), spawnLoc.getPitch());
            fireball = (Fireball) handle.getBukkitEntity();
        } else {
            handle = null;
            fireball = shooter.getWorld().spawn(spawnLoc, Fireball.class);
        }
        fireball.setShooter(shooter);
        fireball.setYield(profile.yield);
        fireball.setIsIncendiary(false);
        fireball.setDirection(cruise);
        fireball.setVelocity(cruise);
        if (handle != null && !handle.world.addEntity(handle, SpawnReason.CUSTOM)) {
            return false;
        }

        EntityTrackerEntry tracker = handle == null ? null : trackFlight(handle, match.getArena().getBounds());
        cooldowns.put(shooter.getUniqueId(), now);

        if (hand.getAmount() <= 1) {
            shooter.setItemInHand(null);
        } else {
            hand.setAmount(hand.getAmount() - 1);
            shooter.setItemInHand(hand);
        }
        shooter.updateInventory();

        TrackedExplosive tracked = new TrackedExplosive(match, shooter.getUniqueId(), profile, true, fireball);
        TRACKED.put(fireball.getUniqueId(), tracked);

        // Keep straight-line motion and cap flight lifetime so missed shots never linger.
        tracked.task = new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                ticks += 2;
                if (fireball.isDead() || match.getState() != MatchState.IN_PROGRESS
                        || ticks >= 120 || !match.getArena().getBounds().contains(fireball.getLocation())) {
                    TRACKED.remove(fireball.getUniqueId());
                    tracked.cleanup(true);
                    return;
                }
                fireball.setVelocity(cruise);
                if (tracker != null) {
                    tracker.broadcast(new PacketPlayOutEntityVelocity(handle));
                }
            }
        }.runTaskTimer(MicetPvP.getInstance(), 2L, 2L);

        shooter.playSound(shooter.getLocation(), Sound.GHAST_FIREBALL, 0.8F, 1.2F);
        return true;
    }

    private static EntityTrackerEntry trackFlight(EntityLargeFireball fireball, Cuboid bounds) {
        WorldServer world = (WorldServer) fireball.world;
        EntityTrackerEntry entry = (EntityTrackerEntry) world.tracker.trackedEntities.get(fireball.getId());
        if (entry != null) {
            // Range is horizontal and square. Respect MicetSpigot's 128-block tracker cap.
            int range = Math.min(128, Math.max(bounds.getSizeX(), bounds.getSizeZ()));
            if (entry.b < range) {
                entry.b = range;
                entry.addNearPlayers();
            }
            entry.c = 4; // Position updates every four ticks instead of ten.
            // MicetSpigot only broadcasts velocityChanged for arrows and EntityProjectile.
            // EntityFireball extends Entity directly, so send its initial velocity explicitly.
            entry.broadcast(new PacketPlayOutEntityVelocity(fireball));
        }
        return entry;
    }

    public static TNTPrimed primeTnt(Match match, Player placer, Block block, ExplosiveProfile profile,
                                     MatchHologramHelper holograms) {
        boolean fight = match.getFireballFightData() != null;
        // MicetSpigot uses the TNT center in 1.7, as in BlockTNT. The 1.8
        // protocol encoder already subtracts half a block for the client.
        Location center = block.getLocation().clone().add(0.5D, fight ? 0.5D : 0.0D, 0.5D);
        block.setType(Material.AIR);

        TNTPrimed tnt = center.getWorld().spawn(center, TNTPrimed.class);
        tnt.setFuseTicks(profile.fuseTicks);
        tnt.setYield(profile.yield);
        tnt.setIsIncendiary(false);

        TrackedExplosive tracked = new TrackedExplosive(match, placer.getUniqueId(), profile, false, tnt);
        TRACKED.put(tnt.getUniqueId(), tracked);

        if (holograms != null) {
            double offset = fight ? FIGHT_TNT_HOLOGRAM_OFFSET : 1.85D;
            tracked.hologram = holograms.create(
                    tnt.getLocation().clone().add(0.0D, offset, 0.0D),
                    formatFuse(profile.fuseTicks)
            );
            tracked.task = new BukkitRunnable() {
                @Override
                public void run() {
                    if (tnt.isDead() || match.getState() != MatchState.IN_PROGRESS) {
                        if (tnt.isDead()) {
                            // Let EntityExplodeEvent clean up tracked map if exploding this tick.
                            if (tracked.hologram != null) {
                                tracked.hologram.delete();
                                tracked.hologram = null;
                            }
                            cancel();
                            return;
                        }
                        TRACKED.remove(tnt.getUniqueId());
                        tracked.cleanup(true);
                        return;
                    }
                    int remaining = Math.max(0, tnt.getFuseTicks());
                    if (tracked.hologram != null) {
                        tracked.hologram.teleport(tnt.getLocation().clone().add(0.0D, offset, 0.0D));
                        tracked.hologram.setLine(0, formatFuse(remaining));
                    }
                }
            }.runTaskTimer(MicetPvP.getInstance(), 2L, 2L);
        }

        center.getWorld().playSound(center, Sound.FUSE, 1.0F, 1.0F);
        return tnt;
    }

    public static boolean handleExplosion(EntityExplodeEvent event, Predicate<Block> canBreak,
                                          Predicate<Player> canBeAffected) {
        Entity entity = event.getEntity();
        TrackedExplosive tracked = entity == null ? null : TRACKED.remove(entity.getUniqueId());
        if (tracked == null) {
            return false;
        }

        tracked.cleanup(false);
        Match match = tracked.match;

        if (match.getState() != MatchState.IN_PROGRESS) {
            event.blockList().clear();
            event.setCancelled(true);
            return true;
        }

        filterExplodedBlocks(event.blockList(), canBreak);
        event.setYield(0.0F);
        match.navigationChanged();

        Location origin = event.getLocation();
        Player shooter = Bukkit.getPlayer(tracked.shooterId);
        MatchTeam shooterTeam = match.getPreviousTeam(tracked.shooterId);

        for (MatchTeam team : match.getTeams()) {
            for (UUID memberUuid : team.getAliveMembers()) {
                Player target = Bukkit.getPlayer(memberUuid);
                if (target == null || !target.isOnline() || match.isSpectator(memberUuid)) {
                    continue;
                }
                if (target.getWorld() != origin.getWorld()) {
                    continue;
                }
                if (canBeAffected != null && !canBeAffected.test(target)) {
                    continue;
                }

                double dist = target.getLocation().distance(origin);
                if (dist > tracked.profile.radius) {
                    continue;
                }

                boolean isSelf = memberUuid.equals(tracked.shooterId);
                boolean isTeammate = !isSelf && shooterTeam != null && team == shooterTeam;
                if (isTeammate) {
                    continue;
                }

                double damage = resolveDamage(isSelf, false, tracked.profile.selfDamage, tracked.profile.enemyDamage);
                Vector knockback = computeKnockbackVector(
                        origin,
                        target.getLocation(),
                        tracked.profile.horizontalKnockback,
                        tracked.profile.verticalKnockback,
                        tracked.profile.radius
                );

                if (isSelf) {
                    if (damage > 0.0D) {
                        target.damage(damage);
                    }
                    if (!target.isDead() && target.isOnline()
                            && match.getTeam(memberUuid) != null && !match.isSpectator(memberUuid)) {
                        target.setFallDistance(0.0F);
                        target.setVelocity(knockback);
                    }
                } else {
                    if (shooter != null && shooter.isOnline()) {
                        match.getLastDamagers().put(memberUuid, tracked.shooterId);
                        if (damage > 0.0D) {
                            target.damage(damage, shooter);
                        }
                    } else if (damage > 0.0D) {
                        target.damage(damage);
                    }
                    if (!target.isDead() && target.isOnline()
                            && match.getTeam(memberUuid) != null && !match.isSpectator(memberUuid)) {
                        target.setVelocity(knockback);
                    }
                }
            }
        }

        return true;
    }

    public static boolean cancelVanillaExplosiveDamage(EntityDamageByEntityEvent event) {
        if (isTracked(event.getDamager())) {
            event.setCancelled(true);
            return true;
        }
        return false;
    }

    public static void clearMatch(Match match) {
        if (match == null) {
            return;
        }
        Iterator<Map.Entry<UUID, TrackedExplosive>> it = TRACKED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, TrackedExplosive> entry = it.next();
            if (entry.getValue().match == match) {
                entry.getValue().cleanup(true);
                it.remove();
            }
        }
    }

    /**
     * Removes any block from the explosion list that is not explicitly permitted
     * to be destroyed by the current mode.
     */
    public static void filterExplodedBlocks(Collection<Block> blocks, Predicate<Block> canBreak) {
        if (blocks == null) {
            return;
        }
        Iterator<Block> it = blocks.iterator();
        while (it.hasNext()) {
            Block block = it.next();
            if (block == null || canBreak == null || !canBreak.test(block)) {
                it.remove();
            }
        }
    }

    /**
     * Resolves explosion damage with strict self-damage cap and zero friendly fire.
     */
    public static double resolveDamage(boolean isSelf, boolean isTeammate, double selfDamage, double enemyDamage) {
        if (isTeammate) {
            return 0.0D;
        }
        return Math.max(0.0D, isSelf ? selfDamage : enemyDamage);
    }

    /**
     * Computes a responsive Minemen Club-style knockback vector from the blast origin.
     */
    public static Vector computeKnockbackVector(Location origin, Location target,
                                                double horizontal, double vertical, double radius) {
        double safeRadius = Math.max(0.5D, radius);
        Vector diff = target.toVector().add(new Vector(0.0D, 0.5D, 0.0D)).subtract(origin.toVector());
        double distance = diff.length();
        double scale = Math.max(0.35D, 1.0D - (distance / (safeRadius * 1.25D)));

        Vector horiz = new Vector(diff.getX(), 0.0D, diff.getZ());
        if (horiz.lengthSquared() < 1.0E-4D) {
            horiz = target.getDirection().setY(0.0D);
        }
        if (horiz.lengthSquared() > 1.0E-4D) {
            horiz.normalize().multiply(horizontal * scale);
        } else {
            horiz = new Vector(0.0D, 0.0D, 0.0D);
        }

        double yBoost = Math.max(0.45D, vertical * scale);
        return new Vector(horiz.getX(), yBoost, horiz.getZ());
    }

    private static String formatFuse(int ticks) {
        double seconds = ticks / 20.0D;
        ChatColor color = ticks <= 20 ? ChatColor.RED : ChatColor.AQUA;
        return color + String.format(Locale.US, "%.2f", seconds);
    }
}
