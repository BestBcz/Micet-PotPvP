package eu.bcz.micetpvp.blockfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class BlockFightListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCombatProtection(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player && isProtected((Player) event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent) {
            Player attacker = PlayerUtils.getDamageSource(((EntityDamageByEntityEvent) event).getDamager());
            if (attacker != null && isProtected(attacker)) {
                event.setCancelled(true);
            }
        }
    }

    private boolean isProtected(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        return match != null && match.getState() == MatchState.IN_PROGRESS
                && match.getBlockFightData() != null
                && match.getBlockFightData().isSpawnProtected(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnvironmentalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(victim);
        if (match == null || match.getBlockFightData() == null) {
            return;
        }

        switch (event.getCause()) {
            case FALL:
                event.setCancelled(true);
                victim.setFallDistance(0.0F);
                break;
            case CONTACT:
            case FIRE:
            case FIRE_TICK:
            case LAVA:
            case SUFFOCATION:
                event.setCancelled(true);
                victim.setFireTicks(0);
                break;
            default:
                break;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(event.getPlayer());
        if (match != null && match.getBlockFightData() != null) {
            match.getBlockFightData().clearSpawnProtection(event.getPlayer());
        }
    }

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        BlockFightMatchData data = event.getMatch().getBlockFightData();
        if (data != null) {
            data.preparePlayersAtStart();
        }
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        clear(event.getMatch());
    }

    @EventHandler
    public void onMatchTerminate(MatchTerminateEvent event) {
        clear(event.getMatch());
    }

    private void clear(Match match) {
        if (match.getBlockFightData() != null) {
            match.getBlockFightData().clear();
        }
    }
}
