package eu.bcz.micetpvp.match.listener;

/** The 1.7 melee critical predicate; sprinting is deliberately not excluded. */
public final class CriticalHitRules {
    private CriticalHitRules() {}

    public static boolean isCritical(boolean disabled, float fallDistance, boolean onGround,
                                     boolean climbing, boolean inWater, boolean blind, boolean riding) {
        return !disabled && fallDistance > 0.0F && !onGround && !climbing && !inWater && !blind && !riding;
    }
}
