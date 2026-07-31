package eu.bcz.micetpvp.topfight;

import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class TopFightListener implements Listener {

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        TopFightMatchData data = event.getMatch().getTopFightData();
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
        if (match.getTopFightData() != null) {
            match.getTopFightData().clear();
        }
    }
}
