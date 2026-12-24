package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Handles auto-spectating for tournament bye teams and seamless match-to-match switching
 * via tournament spectator hotbar items.
 */
public final class TournamentSpectatorController {

    private TournamentSpectatorController() {
    }

    public static void attachByeTeam(EventSession session, EventTeam byeTeam,
                                     List<Match> liveMatches, Random random) {
        if (byeTeam == null) {
            return;
        }
        List<Match> active = filterLiveMatches(liveMatches);
        if (active.isEmpty()) {
            for (Player member : byeTeam.getOnlinePlayers()) {
                MenuText.send(member, "event.tournament-bye-lobby");
            }
            return;
        }
        Match chosen = active.get(random.nextInt(active.size()));
        for (Player member : byeTeam.getOnlinePlayers()) {
            switchSpectatorMatch(member, chosen);
            MenuText.send(member, "event.tournament-bye-spectating");
        }
    }

    public static boolean spectateRandom(EventSession session, Player player,
                                         List<Match> liveMatches, Match exclude, Random random) {
        if (player == null) {
            return false;
        }
        List<Match> candidates = new ArrayList<>();
        for (Match match : filterLiveMatches(liveMatches)) {
            if (match != exclude) {
                candidates.add(match);
            }
        }
        if (candidates.isEmpty()) {
            MenuText.send(player, "event.tournament-spec-no-other-match");
            return false;
        }
        Match target = candidates.get(random.nextInt(candidates.size()));
        switchSpectatorMatch(player, target);
        sendSwitchedMessage(player, target);
        return true;
    }

    public static void switchSpectatorMatch(Player player, Match targetMatch) {
        if (player == null || targetMatch == null) {
            return;
        }
        MicetPvP plugin = MicetPvP.getInstance();
        MatchHandler matchHandler = plugin == null ? null : plugin.getMatchHandler();
        if (matchHandler != null) {
            Match current = matchHandler.getMatchSpectating(player);
            if (current == targetMatch) {
                return;
            }
            if (current != null) {
                current.removeSpectator(player, false);
            }
        }
        targetMatch.addSpectator(player, null);
    }

    public static void detachIfSpectating(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        MicetPvP plugin = MicetPvP.getInstance();
        MatchHandler matchHandler = plugin == null ? null : plugin.getMatchHandler();
        if (matchHandler == null) {
            return;
        }
        Match spectating = matchHandler.getMatchSpectating(player);
        if (spectating != null) {
            spectating.removeSpectator(player, false);
        }
    }

    public static List<Match> filterLiveMatches(List<Match> matches) {
        List<Match> live = new ArrayList<>();
        if (matches == null) {
            return live;
        }
        for (Match match : matches) {
            if (match != null
                    && match.getState() != MatchState.ENDING
                    && match.getState() != MatchState.TERMINATED) {
                live.add(match);
            }
        }
        return live;
    }

    public static String describeTeam(MatchTeam team) {
        if (team == null || team.getAllMembers().isEmpty()) {
            return "Unknown";
        }
        String leader = EventTeam.resolveName(team.getFirstMember());
        return team.getAllMembers().size() == 1 ? leader : leader + "'s Team";
    }

    private static void sendSwitchedMessage(Player player, Match target) {
        if (target.getTeams().size() >= 2) {
            MenuText.send(player, "event.tournament-spec-switched",
                    describeTeam(target.getTeams().get(0)),
                    describeTeam(target.getTeams().get(1)));
        }
    }
}
