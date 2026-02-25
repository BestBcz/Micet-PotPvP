package eu.revils.revilspvp.match.listener;

import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.event.MatchEndEvent;
import eu.revils.revilspvp.match.event.MatchStartEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Objects;

public class MatchComboListener implements Listener {

    private static final int DEFAULT_HIT_DELAY_TICKS = 20;
    private static final int COMBO_HIT_DELAY_TICKS = 1;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStart(MatchStartEvent event) {
        Match match = event.getMatch();

        int noDamageTicks = match.getKitType().getId().contains("COMBO")
                ? COMBO_HIT_DELAY_TICKS
                : DEFAULT_HIT_DELAY_TICKS;

        match.getTeams().forEach(team -> team.getAliveMembers().stream().map(Bukkit::getPlayer)
                .filter(Objects::nonNull)
                .forEach(player -> player.setMaximumNoDamageTicks(noDamageTicks)));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnd(MatchEndEvent event) {
        Match match = event.getMatch();

        match.getTeams().forEach(team -> team.getAllMembers().stream().map(Bukkit::getPlayer)
                .filter(Objects::nonNull)
                .forEach(player -> player.setMaximumNoDamageTicks(DEFAULT_HIT_DELAY_TICKS)));

        match.getSpectators().stream().map(Bukkit::getPlayer)
                .filter(Objects::nonNull)
                .forEach(player -> player.setMaximumNoDamageTicks(DEFAULT_HIT_DELAY_TICKS));
    }
}
