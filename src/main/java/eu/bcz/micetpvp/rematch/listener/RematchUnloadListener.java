package eu.bcz.micetpvp.rematch.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.util.UUID;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class RematchUnloadListener implements Listener {

    @EventHandler
    public void onMatchCountdownStart(MatchCountdownStartEvent event) {
        for (MatchTeam team : event.getMatch().getTeams()) {
            for (UUID uuid : team.getAllMembers()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player) == event.getMatch()) {
                    MicetPvP.getInstance().getRematchHandler().unloadRematchData(player);
                }
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        MicetPvP.getInstance().getRematchHandler().unloadRematchData(event.getPlayer());
    }

}
