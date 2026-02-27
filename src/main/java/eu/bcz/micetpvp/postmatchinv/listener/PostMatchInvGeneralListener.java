package eu.bcz.micetpvp.postmatchinv.listener;

import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.postmatchinv.PostMatchInvHandler;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public final class PostMatchInvGeneralListener implements Listener {

    @EventHandler
    public void onMatchEnd(eu.bcz.micetpvp.match.event.MatchEndEvent event) {
        PostMatchInvHandler postMatchInvHandler = MicetPvP.getInstance().getPostMatchInvHandler();

        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                postMatchInvHandler.recordMatch(event.getMatch());
            }
        }.runTaskLater(MicetPvP.getInstance(), 10L);
    }

    // remove 'old' post match data when their match starts
    @EventHandler
    public void onMatchCountdownStart(MatchCountdownStartEvent event) {
        PostMatchInvHandler postMatchInvHandler = MicetPvP.getInstance().getPostMatchInvHandler();

        for (MatchTeam team : event.getMatch().getTeams()) {
            for (UUID member : team.getAllMembers()) {
                postMatchInvHandler.removePostMatchData(member);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        PostMatchInvHandler postMatchInvHandler = MicetPvP.getInstance().getPostMatchInvHandler();
        UUID playerUuid = event.getPlayer().getUniqueId();

        postMatchInvHandler.removePostMatchData(playerUuid);
    }

}