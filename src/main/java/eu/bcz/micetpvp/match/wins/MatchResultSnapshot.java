package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import java.util.*;
import java.util.function.Predicate;

/** Creation/end-time facts only; safe to use after participants disconnect or start another match. */
public final class MatchResultSnapshot {
    private final List<List<UUID>> teams;
    private final int winner;
    private final boolean ranked;
    private final boolean botMatch;

    public MatchResultSnapshot(List<? extends Collection<UUID>> teams, int winner,
                               boolean ranked, boolean botMatch) {
        List<List<UUID>> copy = new ArrayList<>();
        for (Collection<UUID> team : teams) {
            copy.add(Collections.unmodifiableList(new ArrayList<>(new LinkedHashSet<>(team))));
        }
        this.teams = Collections.unmodifiableList(copy);
        this.winner = winner;
        this.ranked = ranked;
        this.botMatch = botMatch;
    }

    public static MatchResultSnapshot capture(Match match) {
        List<Collection<UUID>> teams = new ArrayList<>();
        for (MatchTeam team : match.getTeams()) teams.add(team.getAllMembers());
        return new MatchResultSnapshot(teams, match.getTeams().indexOf(match.getWinner()), match.isRanked(),
                match.getContext().isBotMatch() || BotDuelHandler.getInstance().isBotMatch(match));
    }

    public Set<UUID> participants() {
        Set<UUID> participants = new LinkedHashSet<>();
        for (List<UUID> team : teams) participants.addAll(team);
        return participants;
    }

    public List<UUID> winners() {
        return winner < 0 || winner >= teams.size() ? Collections.emptyList() : teams.get(winner);
    }

    public Set<UUID> losers() {
        Set<UUID> losers = participants();
        losers.removeAll(winners());
        return winners().isEmpty() ? Collections.emptySet() : losers;
    }

    public boolean isQualificationWin() {
        return !ranked && !winners().isEmpty() && teams.size() == 2
                && teams.get(0).size() == 1 && teams.get(1).size() == 1;
    }

    public boolean hasBots(Predicate<UUID> lookup) {
        if (botMatch) return true;
        for (UUID uuid : participants()) if (lookup.test(uuid)) return true;
        return false;
    }
}
