package eu.bcz.micetpvp.freeze;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Prevents voluntary movement by temporarily removing walking, sprinting and
 * jumping ability. This mirrors the lightweight countdown freeze used by
 * MinemenFree/Practice and does not teleport or mount the player.
 */
public final class PlayerFreezeHandler implements Listener {

    private static final float FROZEN_WALK_SPEED = 0.0F;
    // R3 reports this minimum after setWalkSpeed(0). Each redundant write sends abilities.
    private static final float R3_MIN_WALK_SPEED = 0.0001F;
    private static final int FROZEN_FOOD_LEVEL = 0;
    private static final int FROZEN_JUMP_AMPLIFIER = 200;

    private final Map<UUID, FreezeSession> frozenPlayers = new HashMap<>();

    public PlayerFreezeHandler(MicetPvP plugin) {
        Objects.requireNonNull(plugin, "plugin");

        // Selecting a kit during the countdown resets food and potion effects.
        // Only reapply values that changed, avoiding unnecessary client updates.
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshFrozenPlayers, 1L, 1L);
    }

    /**
     * Freezes a player using movement attributes and a high-level jump effect.
     *
     * @return true if the player is frozen (including when already frozen)
     */
    public boolean freeze(Player player) {
        requirePrimaryThread();
        Objects.requireNonNull(player, "player");

        if (!player.isOnline() || player.isDead()) {
            return false;
        }

        FreezeSession session = frozenPlayers.get(player.getUniqueId());
        if (session == null) {
            session = new FreezeSession(player);
            frozenPlayers.put(player.getUniqueId(), session);
        }

        applyFrozenState(player, session);
        return true;
    }

    /**
     * Restores the movement state the player had before being frozen.
     *
     * @return true if a freeze was removed
     */
    public boolean unfreeze(Player player) {
        requirePrimaryThread();
        Objects.requireNonNull(player, "player");

        FreezeSession session = frozenPlayers.remove(player.getUniqueId());
        if (session == null) {
            return false;
        }

        restorePlayerState(player, session);
        return true;
    }

    public boolean isFrozen(Player player) {
        requirePrimaryThread();
        Objects.requireNonNull(player, "player");
        return frozenPlayers.containsKey(player.getUniqueId());
    }

    public void unfreezeAll() {
        requirePrimaryThread();

        for (UUID playerUuid : new ArrayList<>(frozenPlayers.keySet())) {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player == null) {
                frozenPlayers.remove(playerUuid);
            } else {
                unfreeze(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        unfreeze(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        unfreeze(event.getPlayer());
    }

    private void refreshFrozenPlayers() {
        for (UUID playerUuid : new ArrayList<>(frozenPlayers.keySet())) {
            Player player = Bukkit.getPlayer(playerUuid);
            FreezeSession session = frozenPlayers.get(playerUuid);

            if (player == null || !player.isOnline() || session == null) {
                frozenPlayers.remove(playerUuid);
                continue;
            }

            applyFrozenState(player, session);
        }
    }

    private void applyFrozenState(Player player, FreezeSession session) {
        float walkSpeed = player.getWalkSpeed();
        if (walkSpeed != FROZEN_WALK_SPEED && walkSpeed != R3_MIN_WALK_SPEED) {
            player.setWalkSpeed(FROZEN_WALK_SPEED);
        }
        if (player.getFoodLevel() != FROZEN_FOOD_LEVEL) {
            player.setFoodLevel(FROZEN_FOOD_LEVEL);
        }
        if (player.isSprinting()) {
            player.setSprinting(false);
        }

        PotionEffect currentJumpEffect = getJumpEffect(player);
        if (!isFreezeJumpEffect(currentJumpEffect)) {
            // Preserve a jump effect applied by a selected kit so it can be
            // restored when the countdown finishes.
            if (currentJumpEffect != null) {
                session.jumpEffect = currentJumpEffect;
            }

            player.removePotionEffect(PotionEffectType.JUMP);
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.JUMP,
                    Integer.MAX_VALUE,
                    FROZEN_JUMP_AMPLIFIER), true);
        }
    }

    private void restorePlayerState(Player player, FreezeSession session) {
        player.setWalkSpeed(session.walkSpeed);
        player.setFoodLevel(session.foodLevel);
        player.setSprinting(session.sprinting);

        PotionEffect currentJumpEffect = getJumpEffect(player);
        if (isFreezeJumpEffect(currentJumpEffect)) {
            player.removePotionEffect(PotionEffectType.JUMP);
            if (session.jumpEffect != null) {
                player.addPotionEffect(session.jumpEffect, true);
            }
        } else if (currentJumpEffect == null && session.jumpEffect != null) {
            player.addPotionEffect(session.jumpEffect, true);
        }
    }

    private PotionEffect getJumpEffect(Player player) {
        for (PotionEffect effect : player.getActivePotionEffects()) {
            if (effect.getType().equals(PotionEffectType.JUMP)) {
                return effect;
            }
        }
        return null;
    }

    private boolean isFreezeJumpEffect(PotionEffect effect) {
        return effect != null
                && effect.getType().equals(PotionEffectType.JUMP)
                && effect.getAmplifier() == FROZEN_JUMP_AMPLIFIER;
    }

    private void requirePrimaryThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("PlayerFreezeHandler must be called from the Bukkit primary thread");
        }
    }

    private static final class FreezeSession {
        private final float walkSpeed;
        private final int foodLevel;
        private final boolean sprinting;
        private PotionEffect jumpEffect;

        private FreezeSession(Player player) {
            walkSpeed = player.getWalkSpeed();
            foodLevel = player.getFoodLevel();
            sprinting = player.isSprinting();

            for (PotionEffect effect : player.getActivePotionEffects()) {
                if (effect.getType().equals(PotionEffectType.JUMP)) {
                    jumpEffect = effect;
                    break;
                }
            }
        }
    }
}
