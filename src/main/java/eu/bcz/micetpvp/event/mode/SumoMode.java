package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.util.LegacyFeedback;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/**
 * Sumo event mode: knock opponents off the platform (zero-damage PvP, fall threshold Y + 5 < spawnY).
 */
public final class SumoMode extends AbstractBracketMode {

    @Override
    public EventType getType() {
        return EventType.SUMO;
    }

    @Override
    protected void applyFightKit(EventSession session, Player player) {
        // Sumo fights bare-handed.
    }

    @Override
    public void onMove(EventSession session, PlayerMoveEvent event) {
        super.onMove(session, event);
        if (session.getState() != EventState.RUNNING) {
            return;
        }
        Player player = event.getPlayer();
        EventTeam team = getTeam(player.getUniqueId());
        if (team == null || !team.isFighting() || team.isEliminated(player.getUniqueId())) {
            return;
        }
        Location[] spawns = session.getFirstSpawnLocations();
        if (spawns.length == 0) {
            return;
        }
        if (event.getTo().getBlockY() + 5 < spawns[0].getBlockY()) {
            team.markEliminated(player.getUniqueId());
            if (team.isFinished()) {
                LegacyFeedback.playOrb(player);
                EventTeam winner = team == currentFighter ? currentOpponent : currentFighter;
                if (winner != null) {
                    for (Player opponent : winner.getOnlinePlayers()) {
                        if (!winner.isEliminated(opponent.getUniqueId())) {
                            LegacyFeedback.playOrb(opponent);
                        }
                    }
                }
                checkRoundOutcome(session);
            } else {
                session.moveToSpectator(player, false);
            }
        }
    }

    @Override
    public void onDamage(EventSession session, EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        if (session.isSpectator(victim.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (!session.isParticipant(victim.getUniqueId())) {
            return;
        }
        EventTeam victimTeam = getTeam(victim.getUniqueId());
        if (session.getState() == EventState.RUNNING
                && victimTeam != null
                && victimTeam.isFighting()
                && !victimTeam.isEliminated(victim.getUniqueId())
                && isAllowedPlayerAttack(event, session, victim, victimTeam)) {
            event.setDamage(0.0D);
            event.setCancelled(false);
            return;
        }

        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            victim.setFallDistance(0.0F);
        } else if (event.getCause() == EntityDamageEvent.DamageCause.FIRE
                || event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK
                || event.getCause() == EntityDamageEvent.DamageCause.LAVA) {
            victim.setFireTicks(0);
        }
    }

    private boolean isAllowedPlayerAttack(EntityDamageEvent event, EventSession session,
                                          Player victim, EventTeam victimTeam) {
        if (!(event instanceof EntityDamageByEntityEvent)) {
            return false;
        }
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && event.getCause() != EntityDamageEvent.DamageCause.PROJECTILE) {
            return false;
        }
        EntityDamageByEntityEvent byEntity = (EntityDamageByEntityEvent) event;
        Player damager = PlayerUtils.getDamageSource(byEntity.getDamager());
        if (damager == null || damager.equals(victim)
                || session.isSpectator(damager.getUniqueId())
                || !session.isParticipant(damager.getUniqueId())) {
            return false;
        }
        if (victimTeam.contains(damager.getUniqueId())) {
            return false;
        }
        EventTeam damagerTeam = getTeam(damager.getUniqueId());
        return damagerTeam != null
                && damagerTeam.isFighting()
                && !damagerTeam.isEliminated(damager.getUniqueId());
    }

    @Override
    public void onFoodChange(EventSession session, FoodLevelChangeEvent event) {
        event.setFoodLevel(20);
        event.setCancelled(true);
    }
}
