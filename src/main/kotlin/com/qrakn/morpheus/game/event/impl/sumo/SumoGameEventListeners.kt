package com.qrakn.morpheus.game.event.impl.sumo

import com.qrakn.morpheus.game.GameQueue
import com.qrakn.morpheus.game.GameState
import eu.revils.revilspvp.kt.util.PlayerUtils
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent

class SumoGameEventListeners : Listener {

    @EventHandler
    fun onPlayerMoveEvent(event: PlayerMoveEvent) {
        if (event.from.blockX != event.to.blockX || event.from.blockY != event.to.blockY || event.from.blockZ != event.to.blockZ) {
            val game = GameQueue.getCurrentGame(event.player) ?: return
            val logic = game.logic as? SumoGameEventLogic ?: return
            val participant = logic.get(event.player) ?: return

            if (event.to.blockY + 5 < game.getFirstSpawnLocations()[0].blockY && participant.fighting) {
                participant.died(event.player)

                if (participant.isFinished()) {
                    logic.check()
                } else {
                    game.addSpectator(event.player)
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPlayerDamageEvent(event: EntityDamageEvent) {
        if (event.entity is Player) {
            val player = event.entity as Player
            val game = GameQueue.getCurrentGame(player) ?: return
            val logic = game.logic as? SumoGameEventLogic ?: return

            if (game.event != SumoGameEvent) {
                return
            }

            if (game.spectators.contains(player)) {
                event.isCancelled = true
                return
            }

            if (game.players.contains(player)) {
                val participant = logic.get(player)

                if (game.state == GameState.RUNNING
                        && participant != null
                        && participant.fighting
                        && !participant.hasDied(player)
                        && isAllowedPlayerAttack(event, game, logic, player, participant)) {
                    event.damage = 0.0
                    event.isCancelled = false
                    return
                }

                event.isCancelled = true
                if (event.cause == EntityDamageEvent.DamageCause.FALL) {
                    player.fallDistance = 0.0F
                } else if (event.cause == EntityDamageEvent.DamageCause.FIRE
                        || event.cause == EntityDamageEvent.DamageCause.FIRE_TICK
                        || event.cause == EntityDamageEvent.DamageCause.LAVA) {
                    player.fireTicks = 0
                }
            }
        }
    }

    private fun isAllowedPlayerAttack(
        event: EntityDamageEvent,
        game: com.qrakn.morpheus.game.Game,
        logic: SumoGameEventLogic,
        victim: Player,
        victimParticipant: com.qrakn.morpheus.game.util.team.GameTeam
    ): Boolean {
        if (event !is EntityDamageByEntityEvent) {
            return false
        }

        if (event.cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && event.cause != EntityDamageEvent.DamageCause.PROJECTILE) {
            return false
        }

        val damager = PlayerUtils.getDamageSource(event.damager) ?: return false
        if (damager == victim || game.spectators.contains(damager) || !game.players.contains(damager)) {
            return false
        }

        if (victimParticipant.players.contains(damager)) {
            return false
        }

        val damagerParticipant = logic.get(damager) ?: return false
        return damagerParticipant.fighting && !damagerParticipant.hasDied(damager)
    }

    @EventHandler
    fun onFoodLevelChangeEvent(event: FoodLevelChangeEvent) {
        if (event.entity is Player) {
            val player = event.entity as Player
            val game = GameQueue.getCurrentGame(player) ?: return
            val logic = game.logic as? SumoGameEventLogic ?: return

            if (game.event != SumoGameEvent) {
                return
            }

            if (game.players.contains(player)) {
                event.foodLevel = 20
            }
        }
    }

    @EventHandler
    fun onPlayerDisconnect(event: PlayerQuitEvent) {
        if (event.player is Player) {
            val player = event.player as Player
            val game = GameQueue.getCurrentGame(player)
            if (game != null) {
                if (game.state == GameState.STARTING || game.state == GameState.RUNNING) {
                    if (player.isDead && !player.isOnline) {
                        game.deathOrDisconnect(player)
                    }
                }
            }
        }
    }

}