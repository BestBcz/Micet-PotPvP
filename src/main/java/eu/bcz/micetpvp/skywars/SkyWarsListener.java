package eu.bcz.micetpvp.skywars;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

public final class SkyWarsListener implements Listener {

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        SkyWarsMatchData data = event.getMatch().getSkyWarsData();
        if (data != null) {
            data.preparePlayersAtStart();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTntPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.TNT) {
            return;
        }
        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getSkyWarsData() == null) {
            return;
        }

        SkyWarsMatchData data = match.getSkyWarsData();
        match.unrecordPlacedBlock(event.getBlockPlaced());
        ExplosiveCombatHelper.primeTnt(
                match,
                player,
                event.getBlockPlaced(),
                ExplosiveCombatHelper.ExplosiveProfile.tnt(ModeConfig.skyWarsTntFuseTicks()),
                data.getHolograms()
        );
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVanillaExplosiveDamage(EntityDamageByEntityEvent event) {
        ExplosiveCombatHelper.TrackedExplosive tracked = ExplosiveCombatHelper.getTracked(event.getDamager());
        if (tracked != null && tracked.getMatch().getSkyWarsData() != null) {
            ExplosiveCombatHelper.cancelVanillaExplosiveDamage(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        ExplosiveCombatHelper.TrackedExplosive tracked = ExplosiveCombatHelper.getTracked(event.getEntity());
        if (tracked == null || tracked.getMatch().getSkyWarsData() == null) {
            return;
        }
        SkyWarsMatchData data = tracked.getMatch().getSkyWarsData();
        ExplosiveCombatHelper.handleExplosion(event, data::canExplosionBreak, null);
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
        if (match.getSkyWarsData() != null) {
            match.getSkyWarsData().clear();
        }
    }
}
