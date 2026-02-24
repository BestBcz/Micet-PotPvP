package eu.revils.revilspvp.match.listener;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import eu.revils.revilspvp.match.MatchState;
import eu.revils.revilspvp.match.MatchTeam;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.match.Match;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.projectiles.ProjectileSource;

public class MatchStatsListener implements Listener {

    private static final int BOXING_HIT_DELAY_MILLIS = 1_000; // 20 ticks
    private final Map<String, Long> boxingLastHitAt = new HashMap<>();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getDamager() instanceof Player))
            return;

        Player damager = (Player) event.getDamager();
        Player damaged = (Player) event.getEntity();

        Match damagerMatch = RevilsPvP.getInstance().getMatchHandler().getMatchPlaying(damager);
        if (damagerMatch == null)
            return;

        boolean isBoxing = damagerMatch.getState() == MatchState.IN_PROGRESS
                && damagerMatch.getKitType().getId().toUpperCase().contains("BOXING");

        if (isBoxing && isBoxingHitOnCooldown(damagerMatch, damager, damaged)) {
            return;
        }

        java.util.Map<java.util.UUID, java.util.UUID> lastHitMap = damagerMatch.getLastHit();
        java.util.Map<java.util.UUID, Integer> combos = damagerMatch.getCombos();
        java.util.Map<java.util.UUID, Integer> totalHits = damagerMatch.getTotalHits();
        java.util.Map<java.util.UUID, Integer> longestCombo = damagerMatch.getLongestCombo();

        java.util.UUID lastHit = lastHitMap.put(damager.getUniqueId(), damaged.getUniqueId());
        if (lastHit != null) {
            if (lastHit.equals(damaged.getUniqueId())) {
                combos.put(damager.getUniqueId(), combos.getOrDefault(damager.getUniqueId(), 0) + 1);
            } else {
                combos.put(damager.getUniqueId(), 1);
            }

            longestCombo.put(damager.getUniqueId(),
                    Math.max(combos.get(damager.getUniqueId()), longestCombo.getOrDefault(damager.getUniqueId(), 1)));
        } else {
            combos.put(damager.getUniqueId(), 0);
        }

        totalHits.put(damager.getUniqueId(), totalHits.getOrDefault(damager.getUniqueId(), 0) + 1);

        if (isBoxing) {
            MatchTeam victimTeam = damagerMatch.getTeam(damaged.getUniqueId());
            MatchTeam damagerTeam = damagerMatch.getTeam(damager.getUniqueId());

            if (victimTeam != null && victimTeam != damagerTeam
                    && totalHits.getOrDefault(damager.getUniqueId(), 0) >= 100) {
                // Keep boxing end behavior consistent with normal death flow
                // (death animation, event chain, and spectator conversion).
                damaged.setHealth(0.0D);
            }
        }

        while (lastHitMap.values().remove(damager.getUniqueId()))
            ;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionLaunch(ProjectileLaunchEvent event) {
        Projectile thrownEntity = event.getEntity();
        if (!(thrownEntity instanceof ThrownPotion))
            return;

        ThrownPotion thrownPotion = (ThrownPotion) thrownEntity;

        ProjectileSource projectileSource = thrownPotion.getShooter();
        if (!(projectileSource instanceof Player))
            return;

        Player player = (Player) projectileSource;
        Match match = RevilsPvP.getInstance().getMatchHandler().getMatchPlaying(player);

        if (match == null)
            return;

        match.getMissedPots().put(player.getUniqueId(),
                match.getMissedPots().getOrDefault(player.getUniqueId(), 0) + 1);

        UUID uuid = player.getUniqueId();

        if (isHealthPotion(thrownPotion)) {
            match.getThrownHp().put(uuid, match.getThrownHp().getOrDefault(uuid, 0.0D) + 1.0D);
            match.getMissedHp().put(uuid, match.getMissedHp().getOrDefault(uuid, 0.0D) + 1.0D);
        } else if (isDebuffPotion(thrownPotion)) {
            match.getThrownDebuffs().put(uuid, match.getThrownDebuffs().getOrDefault(uuid, 0.0D) + 1.0D);
            match.getMissedDebuffs().put(uuid, match.getMissedDebuffs().getOrDefault(uuid, 0.0D) + 1.0D);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        ThrownPotion thrownPotion = event.getEntity();
        ProjectileSource projectileSource = thrownPotion.getShooter();

        if (!(projectileSource instanceof Player))
            return;

        Player player = (Player) projectileSource;
        Match match = RevilsPvP.getInstance().getMatchHandler().getMatchPlaying(player);

        if (match == null)
            return;

        UUID shooterUid = player.getUniqueId();


        if (isHealthPotion(thrownPotion)) {
            if (event.getIntensity(player) > 0.6D) {
                match.getMissedPots().put(
                        shooterUid,
                        Math.max(match.getMissedPots().getOrDefault(shooterUid, 1) - 1, 0));
            }

            // HP Accuracy Logic
            match.getMissedHp().put(
                    shooterUid,
                    Math.max(match.getMissedHp().getOrDefault(shooterUid, 1.0D) - event.getIntensity(player), 0.0D));

        } else if (isDebuffPotion(thrownPotion)) {
            for (LivingEntity affectedEntity : event.getAffectedEntities()) {
                if (affectedEntity instanceof Player) {
                    // Check if affected entity is ENEMY
                    if (match.getTeam(affectedEntity.getUniqueId()) != match.getTeam(shooterUid)) {
                        match.getMissedDebuffs().put(
                                shooterUid,
                                Math.max(match.getMissedDebuffs().getOrDefault(shooterUid, 1.0D)
                                        - event.getIntensity(affectedEntity), 0.0D));
                    }
                }
            }
        }
    }

    private boolean isBoxingHitOnCooldown(Match match, Player damager, Player damaged) {
        MatchTeam victimTeam = match.getTeam(damaged.getUniqueId());
        MatchTeam damagerTeam = match.getTeam(damager.getUniqueId());

        if (victimTeam == null || victimTeam == damagerTeam) {
            return true;
        }

        String cooldownKey = System.identityHashCode(match) + ":" + damager.getUniqueId() + ":" + damaged.getUniqueId();
        long currentTime = System.currentTimeMillis();
        Long lastHitAt = boxingLastHitAt.get(cooldownKey);

        if (lastHitAt != null && currentTime - lastHitAt < BOXING_HIT_DELAY_MILLIS) {
            return true;
        }

        if (boxingLastHitAt.size() > 5_000) {
            boxingLastHitAt.clear();
        }

        boxingLastHitAt.put(cooldownKey, currentTime);
        return false;
    }

    private boolean isHealthPotion(ThrownPotion potion) {
        for (org.bukkit.potion.PotionEffect effect : potion.getEffects()) {
            if (effect.getType().equals(org.bukkit.potion.PotionEffectType.HEAL) ||
                    effect.getType().equals(org.bukkit.potion.PotionEffectType.REGENERATION)) {
                return true;
            }
        }
        return false;
    }

    private boolean isDebuffPotion(ThrownPotion potion) {
        for (org.bukkit.potion.PotionEffect effect : potion.getEffects()) {
            org.bukkit.potion.PotionEffectType type = effect.getType();
            if (type.equals(org.bukkit.potion.PotionEffectType.POISON) ||
                    type.equals(org.bukkit.potion.PotionEffectType.SLOW) ||
                    type.equals(org.bukkit.potion.PotionEffectType.WEAKNESS) ||
                    type.equals(org.bukkit.potion.PotionEffectType.HARM) ||
                    type.equals(org.bukkit.potion.PotionEffectType.WITHER)) {
                return true;
            }
        }
        return false;
    }
    /*
     * @EventHandler(priority = EventPriority.MONITOR)
     * public void onMatchEnd(MatchEndEvent event) {
     * Match match = event.getMatch();
     * match.getTeams().forEach(team -> {
     * if (match.getWinner() == team) {
     * team.getAllMembers().forEach(RevilsPvP.getInstance().getWinsMap()::
     * incrementWins);
     * } else {
     * team.getAllMembers().forEach(RevilsPvP.getInstance().getLossMap()::
     * incrementLosses);
     * }
     * });
     * }
     */
}
