package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Central configuration reader for Fireball Fight, Block Fight (Placement),
 * Emerald Rush, and SkyWars with Minemen Club-aligned defaults.
 */
public final class ModeConfig {

    private ModeConfig() {
    }

    private static FileConfiguration config() {
        MicetPvP plugin = MicetPvP.getInstance();
        if (plugin == null) {
            return null;
        }
        try {
            return plugin.getConfig();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static int getInt(String path, int def) {
        FileConfiguration cfg = config();
        return cfg == null ? def : cfg.getInt(path, def);
    }

    private static double getDouble(String path, double def) {
        FileConfiguration cfg = config();
        return cfg == null ? def : cfg.getDouble(path, def);
    }

    // ---- Fireball Fight ----

    public static int fireballRespawnDelayTicks() {
        return Math.max(0, getInt("Modes.FireballFight.RespawnDelayTicks", 60));
    }

    public static int fireballSpawnProtectionTicks() {
        return Math.max(0, getInt("Modes.FireballFight.SpawnProtectionTicks", 30));
    }

    public static int fireballVoidDistance() {
        return Math.max(1, getInt("Modes.FireballFight.VoidDistanceBelowSpawn", 15));
    }

    public static int fireballMaxBuildHeight() {
        return Math.max(1, getInt("Modes.FireballFight.MaxBuildHeightAboveSpawn", 10));
    }

    public static int fireballCooldownTicks() {
        return Math.max(0, getInt("Modes.FireballFight.FireballCooldownTicks", 10));
    }

    public static double fireballSpeed() {
        return Math.max(0.2D, getDouble("Modes.FireballFight.FireballSpeed", 1.5D));
    }

    public static float fireballYield() {
        return (float) Math.max(0.5D, getDouble("Modes.FireballFight.FireballYield", 2.2D));
    }

    public static double fireballHorizontalKnockback() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.FireballHorizontalKnockback", 1.35D));
    }

    public static double fireballVerticalKnockback() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.FireballVerticalKnockback", 1.05D));
    }

    public static double fireballSelfDamage() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.FireballSelfDamage", 1.5D));
    }

    public static double fireballEnemyDamage() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.FireballEnemyDamage", 4.0D));
    }

    public static int fireballTntFuseTicks() {
        return Math.max(10, getInt("Modes.FireballFight.TntFuseTicks", 70));
    }

    public static float fireballTntYield() {
        return (float) Math.max(0.5D, getDouble("Modes.FireballFight.TntYield", 3.0D));
    }

    public static double fireballTntHorizontalKnockback() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.TntHorizontalKnockback", 1.55D));
    }

    public static double fireballTntVerticalKnockback() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.TntVerticalKnockback", 1.15D));
    }

    public static double fireballTntSelfDamage() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.TntSelfDamage", 2.0D));
    }

    public static double fireballTntEnemyDamage() {
        return Math.max(0.0D, getDouble("Modes.FireballFight.TntEnemyDamage", 5.0D));
    }

    // ---- Top Fight ----

    public static int topFightDecaySeconds() {
        return Math.max(1, getInt("Modes.TopFight.BlockDecaySeconds", 8));
    }

    public static int topFightDecayCrackSeconds() {
        return Math.max(1, Math.min(topFightDecaySeconds(),
                getInt("Modes.TopFight.BlockDecayCrackSeconds", 3)));
    }

    public static int topFightMaxWoolRefund() {
        return Math.max(1, getInt("Modes.TopFight.MaxWoolRefund", 16));
    }

    // ---- Block Fight (Placement) ----

    public static int blockFightHitLimit() {
        return Math.max(1, getInt("Modes.BlockFight.HitLimit", 50));
    }

    public static int blockFightVoidPenaltyHits() {
        return Math.max(1, getInt("Modes.BlockFight.VoidPenaltyHits", 10));
    }

    public static int blockFightHitCooldownMillis() {
        return Math.max(0, getInt("Modes.BlockFight.HitCooldownMillis", 500));
    }

    public static int blockFightSpawnProtectionTicks() {
        return Math.max(0, getInt("Modes.BlockFight.SpawnProtectionTicks", 30));
    }

    public static int blockFightVoidDistance() {
        return Math.max(1, getInt("Modes.BlockFight.VoidDistanceBelowSpawn", 15));
    }

    public static int blockFightMaxBuildHeight() {
        return Math.max(1, getInt("Modes.BlockFight.MaxBuildHeightAboveSpawn", 10));
    }

    // ---- Emerald Rush ----

    public static int emeraldRushStartingLives() {
        return Math.max(1, getInt("Modes.EmeraldRush.StartingLives", 8));
    }

    public static int emeraldRushRespawnDelayTicks() {
        return Math.max(0, getInt("Modes.EmeraldRush.RespawnDelayTicks", 60));
    }

    public static int emeraldRushSpawnProtectionTicks() {
        return Math.max(0, getInt("Modes.EmeraldRush.SpawnProtectionTicks", 30));
    }

    public static int emeraldRushLifeBlockRespawnSeconds() {
        return Math.max(1, getInt("Modes.EmeraldRush.LifeBlockRespawnSeconds", 3));
    }

    public static int emeraldRushVoidDistance() {
        return Math.max(1, getInt("Modes.EmeraldRush.VoidDistanceBelowSpawn", 15));
    }

    public static int emeraldRushMaxBuildHeight() {
        return Math.max(1, getInt("Modes.EmeraldRush.MaxBuildHeightAboveSpawn", 10));
    }

    public static int emeraldRushMidGeneratorSeconds() {
        return Math.max(3, getInt("Modes.EmeraldRush.MidGeneratorIntervalSeconds", 12));
    }

    public static int emeraldRushSideGeneratorSeconds() {
        return Math.max(3, getInt("Modes.EmeraldRush.SideGeneratorIntervalSeconds", 18));
    }

    public static int emeraldRushMaxNearbyDrops() {
        return Math.max(1, getInt("Modes.EmeraldRush.GeneratorMaxNearbyDrops", 4));
    }

    public static double emeraldRushDepositRadius() {
        return Math.max(1.0D, getDouble("Modes.EmeraldRush.DepositRadius", 2.5D));
    }

    public static int emeraldRushBridgeEggMaxBlocks() {
        return Math.max(5, getInt("Modes.EmeraldRush.BridgeEggMaxBlocks", 25));
    }

    public static int emeraldRushEnderPearlUnlockSeconds() {
        return Math.max(0, getInt("Modes.EmeraldRush.EnderPearlUnlockSeconds", 30));
    }

    public static int emeraldRushDamagePotionUnlockSeconds() {
        return Math.max(0, getInt("Modes.EmeraldRush.DamagePotionUnlockSeconds", 20));
    }

    public static int emeraldRushInvisibilityUnlockSeconds() {
        return Math.max(0, getInt("Modes.EmeraldRush.InvisibilityUnlockSeconds", 20));
    }

    public static int emeraldRushShopCost(String key, int defaultCost) {
        return Math.max(1, getInt("Modes.EmeraldRush.ShopCosts." + key, defaultCost));
    }

    // ---- SkyWars ----

    public static int skyWarsVoidDistance() {
        return Math.max(1, getInt("Modes.SkyWars.VoidDistanceBelowSpawn", 15));
    }

    public static int skyWarsTntFuseTicks() {
        return Math.max(10, getInt("Modes.SkyWars.TntFuseTicks", 40));
    }
}
