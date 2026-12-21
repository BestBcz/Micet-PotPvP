package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchEndReason;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.revils.revilspvp.kt.util.TimeUtils;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.concurrent.TimeUnit;

public final class MatchDurationLimitListener implements Listener {

    private static final int DURATION_LIMIT_SECONDS = (int) TimeUnit.HOURS.toSeconds(1);
    private static final String TIME_WARNING_MESSAGE = ChatColor.RED + "The match will end in a draw in %s.";
    private static final String TIME_EXCEEDED_MESSAGE = ChatColor.RED.toString() + ChatColor.BOLD
            + "Match time reached %s. The match ended in a draw.";

    @EventHandler
    public void onMatchCountdownEnd(MatchStartEvent event) {
        Match match = event.getMatch();

        new BukkitRunnable() {

            int secondsRemaining = DURATION_LIMIT_SECONDS;

            @Override
            public void run() {
                if (match.getState() != MatchState.IN_PROGRESS) {
                    cancel();
                    return;
                }

                switch (secondsRemaining) {
                    case 120:
                    case 60:
                    case 30:
                    case 15:
                    case 10:
                    case 5:
                        match.messageAll(String.format(TIME_WARNING_MESSAGE, TimeUtils.formatIntoDetailedString(secondsRemaining)));
                        break;
                    case 0:
                        match.messageAll(String.format(TIME_EXCEEDED_MESSAGE, TimeUtils.formatIntoDetailedString(DURATION_LIMIT_SECONDS)));
                        match.endMatch(MatchEndReason.DURATION_LIMIT_EXCEEDED);
                        break;
                    default:
                        break;
                }

                secondsRemaining--;
            }

        }.runTaskTimer(MicetPvP.getInstance(), 0L, 20L);
    }

}
