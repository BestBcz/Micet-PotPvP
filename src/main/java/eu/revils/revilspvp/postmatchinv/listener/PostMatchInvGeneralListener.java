package eu.revils.revilspvp.postmatchinv.listener;

import eu.revils.revilspvp.match.event.MatchCountdownStartEvent;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.match.MatchTeam;
import eu.revils.revilspvp.postmatchinv.PostMatchInvHandler;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public final class PostMatchInvGeneralListener implements Listener {

    @EventHandler
    public void onMatchEnd(eu.revils.revilspvp.match.event.MatchEndEvent event) {
        PostMatchInvHandler postMatchInvHandler = RevilsPvP.getInstance().getPostMatchInvHandler();

        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                postMatchInvHandler.recordMatch(event.getMatch());
            }
        }.runTaskLater(RevilsPvP.getInstance(), 10L);
    }

    // remove 'old' post match data when their match starts
    @EventHandler
    public void onMatchCountdownStart(MatchCountdownStartEvent event) {
        PostMatchInvHandler postMatchInvHandler = RevilsPvP.getInstance().getPostMatchInvHandler();

        for (MatchTeam team : event.getMatch().getTeams()) {
            for (UUID member : team.getAllMembers()) {
                postMatchInvHandler.removePostMatchData(member);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        PostMatchInvHandler postMatchInvHandler = RevilsPvP.getInstance().getPostMatchInvHandler();
        UUID playerUuid = event.getPlayer().getUniqueId();

        postMatchInvHandler.removePostMatchData(playerUuid);
    }

}