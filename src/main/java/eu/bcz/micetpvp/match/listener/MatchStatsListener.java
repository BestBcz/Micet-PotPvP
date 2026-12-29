package eu.bcz.micetpvp.match.listener;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import eu.bcz.micetpvp.match.BoxingRules;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.util.LegacyFeedback;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.projectiles.ProjectileSource;

public class MatchStatsListener implements Listener {

    private static final int BOXING_HIT_DELAY_MILLIS = 500; //10 tick
    private final Map<String, Long> boxingLastHitAt = new HashMap<>();
    private final MatchHealthDisplayListener healthDisplayListener;

    public MatchStatsListener(MatchHealthDisplayListener healthDisplayListener) {
        this.healthDisplayListener = healthDisplayListener;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockAttempt(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Material material = event.getMaterial();
        if (material == null || !material.name().endsWith("_SWORD")) {
            return;
        }

        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS
                || match.hasBlockHitReductionAvailable(player.getUniqueId())) {
            return;
        }

        // Prevent the blocking state before the next damage event is created.
        // Removing only DamageModifier.BLOCKING afterwards leaves armor and
        // enchantment modifiers calculated from the already-halved damage.
        event.setUseItemInHand(Event.Result.DENY);
        stopBlocking(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getDamager() instanceof Player)
                || event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK)
            return;

        Player damager = (Player) event.getDamager();
        Player damaged = (Player) event.getEntity();

        Match damagerMatch = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(damager);
        if (damagerMatch == null || damagerMatch.getState() != MatchState.IN_PROGRESS
                || MicetPvP.getInstance().getMatchHandler().getMatchPlaying(damaged) != damagerMatch
                || damagerMatch.getTeam(damager.getUniqueId()) == null
                || damagerMatch.getTeam(damaged.getUniqueId()) == null
                || damagerMatch.getTeam(damager.getUniqueId()) == damagerMatch.getTeam(damaged.getUniqueId()))
            return;

        boolean isBoxing = damagerMatch.getState() == MatchState.IN_PROGRESS
                && BoxingRules.isBoxing(damagerMatch);
        boolean isBlockFight = damagerMatch.getState() == MatchState.IN_PROGRESS
                && damagerMatch.getBlockFightData() != null;

        if (isBlockFight && !damagerMatch.getBlockFightData().checkWeaponOrWarn(damager)) {
            return;
        }

        if ((isBoxing && isBoxingHitOnCooldown(damagerMatch, damager, damaged))
                || (isBlockFight && damagerMatch.getBlockFightData().isHitOnCooldown(
                        damager.getUniqueId(), damaged.getUniqueId(), System.currentTimeMillis()))) {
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

        // This runs before Boxing can synchronously kill the victim and capture the winner.
        if (isCriticalHit(damager)) {
            damagerMatch.getCriticalHits().merge(damager.getUniqueId(), 1, Integer::sum);
        }

        if (damaged.isBlocking() && hasBlockingDamageReduction(event)) {
            damagerMatch.recordBlockedHit(damaged.getUniqueId());

            if (MicetPvP.getInstance().getSettingHandler().getSetting(damaged, Setting.BLOCK_HIT_SOUND)) {
                damaged.playSound(damaged.getLocation(), Sound.ANVIL_LAND, 1.0F, 1.0F);
            }

            if (!damagerMatch.hasBlockHitReductionAvailable(damaged.getUniqueId())) {
                stopBlocking(damaged);
            }
        }

        if (isBoxing) {
            MatchTeam victimTeam = damagerMatch.getTeam(damaged.getUniqueId());
            MatchTeam damagerTeam = damagerMatch.getTeam(damager.getUniqueId());

            if (victimTeam != null && victimTeam != damagerTeam) {
                healthDisplayListener.refreshBoxingDisplay(damaged, damagerMatch);
            }

            if (victimTeam != null && victimTeam != damagerTeam
                    && totalHits.getOrDefault(damager.getUniqueId(), 0) >= BoxingRules.HIT_LIMIT) {
                // Keep boxing end behavior consistent with normal death flow
                // (death animation, event chain, and spectator conversion).
                LegacyFeedback.playOrb(damager);
                damagerMatch.eliminateOnScore(damaged);
            }
        }

        if (isBlockFight) {
            MatchTeam victimTeam = damagerMatch.getTeam(damaged.getUniqueId());
            MatchTeam damagerTeam = damagerMatch.getTeam(damager.getUniqueId());
            if (victimTeam != null && victimTeam != damagerTeam) {
                damagerMatch.getBlockFightData().recordValidHit(damager, damaged);
                healthDisplayListener.refreshMatchDisplay(damagerMatch);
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
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);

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
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);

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

    private boolean isCriticalHit(Player player) {
        net.minecraft.server.v1_8_R3.EntityPlayer handle = ((CraftPlayer) player).getHandle();
        // Keep the predicate identical to EntityHuman.attack in the bundled mSpigot.
        return CriticalHitRules.isCritical(handle.world.spigotConfig.disablePlayerCrits,
                handle.fallDistance, handle.onGround, handle.k_(), handle.V(),
                handle.hasEffect(net.minecraft.server.v1_8_R3.MobEffectList.BLINDNESS), handle.vehicle != null);
    }

    private boolean hasBlockingDamageReduction(EntityDamageByEntityEvent event) {
        try {
            return event.isApplicable(DamageModifier.BLOCKING) && event.getDamage(DamageModifier.BLOCKING) < 0.0D;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private void stopBlocking(Player player) {
        ((CraftPlayer) player).getHandle().bV();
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
     * team.getAllMembers().forEach(MicetPvP.getInstance().getWinsMap()::
     * incrementWins);
     * } else {
     * team.getAllMembers().forEach(MicetPvP.getInstance().getLossMap()::
     * incrementLosses);
     * }
     * });
     * }
     */
}
