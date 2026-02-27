package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

public class MatchFreezeListener implements Listener {

    @EventHandler
    public void onCountdownEnd(PlayerMoveEvent event) {
        Player player = event.getPlayer();

        Location from = event.getFrom();
        Location to = event.getTo();

        if (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ()) return;

        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);

        if (match == null || match.getState() != MatchState.COUNTDOWN) return;

        String kitId = match.getKitType().getId();
        if (!kitId.equals("SUMO") && !kitId.equals("CAVEUHC")) return;

        event.getPlayer().teleport(from);
    }

}
