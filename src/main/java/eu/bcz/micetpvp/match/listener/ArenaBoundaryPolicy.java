package eu.bcz.micetpvp.match.listener;

import eu.revils.revilspvp.kt.util.Cuboid;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

/**
 * Pure boundary resolution for in-match players hitting horizontal or ceiling
 * arena bounds. Avoids cancelling {@code PlayerMoveEvent} mid-air (which freezes
 * Y velocity and triggers anti-cheat fly/hover false positives).
 */
public final class ArenaBoundaryPolicy {

    /**
     * Overflow distance (blocks past the cuboid horizontal face) handled with a
     * smooth inward velocity nudge instead of a position teleport packet.
     */
    public static final double SOFT_HORIZONTAL_BUFFER = 1.5D;

    /**
     * Distance inside the violated horizontal face used when a hard clamp is required.
     */
    public static final double HARD_CLAMP_INSET = 0.5D;

    /**
     * Horizontal speed applied inward away from a violated side boundary.
     */
    public static final double HORIZONTAL_PUSH_SPEED = 0.50D;

    /**
     * Downward speed applied when pressing upward against the arena ceiling.
     */
    public static final double CEILING_PUSH_DOWN_SPEED = -0.25D;

    /**
     * Minimum gap between soft velocity nudges so players are not over-boosted.
     */
    public static final long PUSH_COOLDOWN_NANOS = 100_000_000L; // 100ms (~2 ticks)

    private ArenaBoundaryPolicy() {
    }

    public enum ActionType {
        ALLOW,
        SOFT_PUSH,
        HARD_CLAMP
    }

    public static final class Decision {
        private final ActionType type;
        private final Location clampedLocation;
        private final Vector velocity;

        private Decision(ActionType type, Location clampedLocation, Vector velocity) {
            this.type = type;
            this.clampedLocation = clampedLocation;
            this.velocity = velocity;
        }

        public static Decision allow() {
            return new Decision(ActionType.ALLOW, null, null);
        }

        public static Decision softPush(Vector velocity) {
            return new Decision(ActionType.SOFT_PUSH, null, velocity);
        }

        public static Decision hardClamp(Location clampedLocation, Vector velocity) {
            return new Decision(ActionType.HARD_CLAMP, clampedLocation, velocity);
        }

        public ActionType getType() {
            return type;
        }

        public Location getClampedLocation() {
            return clampedLocation;
        }

        public Vector getVelocity() {
            return velocity;
        }
    }

    public static boolean isWithinEffectiveBounds(Cuboid bounds, Location location) {
        if (bounds == null || location == null) {
            return true;
        }
        return bounds.contains(location)
                && bounds.contains(location.getBlockX(), location.getBlockY() + 2, location.getBlockZ());
    }

    /**
     * Resolves how to handle a non-void out-of-bounds move for an active match
     * participant. Callers must handle void ({@code to.getBlockY() <= bounds.getLowerY()}),
     * spectators, countdowns, and special elimination modes before invoking this method.
     */
    public static Decision resolve(Cuboid bounds, Location from, Location to, Vector currentVelocity,
                                   Location fallbackSpawn, boolean canSoftPush) {
        int lowerX = bounds.getLowerX();
        int upperX = bounds.getUpperX();
        int lowerY = bounds.getLowerY();
        int upperY = bounds.getUpperY();
        int lowerZ = bounds.getLowerZ();
        int upperZ = bounds.getUpperZ();

        double minX = lowerX;
        double maxX = upperX + 1.0D;
        double minZ = lowerZ;
        double maxZ = upperZ + 1.0D;

        boolean outMinX = to.getBlockX() < lowerX;
        boolean outMaxX = to.getBlockX() > upperX;
        boolean outMinZ = to.getBlockZ() < lowerZ;
        boolean outMaxZ = to.getBlockZ() > upperZ;
        boolean outHorizontal = outMinX || outMaxX || outMinZ || outMaxZ;

        double xOverflow = outMinX ? Math.max(0.0D, minX - to.getX())
                : (outMaxX ? Math.max(0.0D, to.getX() - maxX) : 0.0D);
        double zOverflow = outMinZ ? Math.max(0.0D, minZ - to.getZ())
                : (outMaxZ ? Math.max(0.0D, to.getZ() - maxZ) : 0.0D);
        double maxHorizontalOverflow = Math.max(xOverflow, zOverflow);

        int pushDirX = outMinX ? 1 : (outMaxX ? -1 : 0);
        int pushDirZ = outMinZ ? 1 : (outMaxZ ? -1 : 0);

        boolean ceilingSoft = to.getBlockY() + 2 > upperY;
        boolean ceilingHard = to.getBlockY() >= upperY;

        if (!outHorizontal && !ceilingSoft) {
            return Decision.allow();
        }

        // If the player only touched the ceiling buffer (not above upperY) and is
        // already moving downward, never interfere — let gravity bring them down.
        if (!outHorizontal && ceilingSoft && !ceilingHard && to.getY() <= from.getY()) {
            return Decision.allow();
        }

        Vector baseVel = currentVelocity == null ? new Vector(0.0D, 0.0D, 0.0D) : currentVelocity.clone();
        Vector pushVel = buildInwardVelocity(baseVel, pushDirX, pushDirZ, ceilingSoft && to.getY() >= from.getY());

        boolean requiresHardClamp = (outHorizontal && maxHorizontalOverflow > SOFT_HORIZONTAL_BUFFER) || ceilingHard;
        if (requiresHardClamp) {
            Location clamped = buildSafeClampedLocation(bounds, from, to, pushDirX, pushDirZ,
                    outHorizontal, ceilingSoft, lowerY, upperY, fallbackSpawn);
            return Decision.hardClamp(clamped, pushVel);
        }

        // Soft zone: if the player is already moving back toward the interior on every
        // violated axis, let them glide back naturally without extra velocity pulses.
        if (isAlreadyReturningInward(from, to, pushDirX, pushDirZ, ceilingSoft)) {
            return Decision.allow();
        }

        if (!canSoftPush) {
            return Decision.allow();
        }

        return Decision.softPush(pushVel);
    }

    private static boolean isAlreadyReturningInward(Location from, Location to,
                                                    int pushDirX, int pushDirZ, boolean ceilingSoft) {
        boolean xOk = pushDirX == 0
                || (pushDirX > 0 ? to.getX() > from.getX() + 0.01D : to.getX() < from.getX() - 0.01D);
        boolean zOk = pushDirZ == 0
                || (pushDirZ > 0 ? to.getZ() > from.getZ() + 0.01D : to.getZ() < from.getZ() - 0.01D);
        boolean yOk = !ceilingSoft || to.getY() < from.getY() - 0.01D;
        return xOk && zOk && yOk;
    }

    private static Vector buildInwardVelocity(Vector base, int pushDirX, int pushDirZ, boolean pushDown) {
        double vx = base.getX();
        double vy = base.getY();
        double vz = base.getZ();

        if (pushDirX != 0) {
            vx = pushDirX * HORIZONTAL_PUSH_SPEED;
        }
        if (pushDirZ != 0) {
            vz = pushDirZ * HORIZONTAL_PUSH_SPEED;
        }

        if (pushDown) {
            vy = Math.min(vy, CEILING_PUSH_DOWN_SPEED);
        } else if (pushDirX != 0 || pushDirZ != 0) {
            // Never lift the player upward when pushing away from a side wall; keep
            // natural downward motion so they land cleanly on the arena floor.
            vy = Math.min(vy, 0.0D);
        }

        return new Vector(vx, vy, vz);
    }

    private static Location buildSafeClampedLocation(Cuboid bounds, Location from, Location to,
                                                     int pushDirX, int pushDirZ,
                                                     boolean outHorizontal, boolean ceilingSoft,
                                                     int lowerY, int upperY, Location fallbackSpawn) {
        double safeMinX = bounds.getLowerX() + HARD_CLAMP_INSET;
        double safeMaxX = bounds.getUpperX() + 1.0D - HARD_CLAMP_INSET;
        if (safeMinX > safeMaxX) {
            double midX = (bounds.getLowerX() + bounds.getUpperX() + 1.0D) * 0.5D;
            safeMinX = midX;
            safeMaxX = midX;
        }

        double safeMinZ = bounds.getLowerZ() + HARD_CLAMP_INSET;
        double safeMaxZ = bounds.getUpperZ() + 1.0D - HARD_CLAMP_INSET;
        if (safeMinZ > safeMaxZ) {
            double midZ = (bounds.getLowerZ() + bounds.getUpperZ() + 1.0D) * 0.5D;
            safeMinZ = midZ;
            safeMaxZ = midZ;
        }

        double targetX = outHorizontal ? clamp(to.getX(), safeMinX, safeMaxX) : to.getX();
        double targetZ = outHorizontal ? clamp(to.getZ(), safeMinZ, safeMaxZ) : to.getZ();

        double maxSafeY = Math.max(lowerY + 1.0D, upperY - 2.0D);
        double targetY = ceilingSoft ? Math.min(to.getY(), maxSafeY) : to.getY();

        Location candidate = new Location(to.getWorld(), targetX, targetY, targetZ, to.getYaw(), to.getPitch());
        if (isPassable(candidate)) {
            return candidate;
        }

        // Try stepping slightly further inward away from solid border walls.
        for (int step = 1; step <= 2; step++) {
            double shiftedX = clamp(targetX + pushDirX * step, safeMinX, safeMaxX);
            double shiftedZ = clamp(targetZ + pushDirZ * step, safeMinZ, safeMaxZ);
            Location inward = new Location(to.getWorld(), shiftedX, targetY, shiftedZ, to.getYaw(), to.getPitch());
            if (isPassable(inward)) {
                return inward;
            }
        }

        // Try stepping up 1-2 blocks without exceeding the ceiling limit.
        for (int dy = 1; dy <= 2; dy++) {
            double raisedY = targetY + dy;
            if (raisedY <= maxSafeY) {
                Location raised = new Location(to.getWorld(), targetX, raisedY, targetZ, to.getYaw(), to.getPitch());
                if (isPassable(raised)) {
                    return raised;
                }
            }
        }

        if (from != null && isWithinEffectiveBounds(bounds, from) && isPassable(from)) {
            Location safeFrom = from.clone();
            safeFrom.setYaw(to.getYaw());
            safeFrom.setPitch(to.getPitch());
            return safeFrom;
        }

        if (fallbackSpawn != null) {
            return fallbackSpawn.clone();
        }
        return candidate;
    }

    private static boolean isPassable(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return true;
        }
        int bx = location.getBlockX();
        int by = location.getBlockY();
        int bz = location.getBlockZ();
        Block feet = world.getBlockAt(bx, by, bz);
        Block head = world.getBlockAt(bx, by + 1, bz);
        if (feet == null || head == null) {
            return true;
        }
        return !feet.getType().isSolid() && !head.getType().isSolid();
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
