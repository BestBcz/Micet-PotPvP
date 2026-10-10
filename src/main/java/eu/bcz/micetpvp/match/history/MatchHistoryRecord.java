package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.bcz.micetpvp.elo.EloCalculator;
import lombok.Getter;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Durable data with no live Player, Match, Arena or KitType references. */
@Getter
public final class MatchHistoryRecord {
    public static final int LIMIT = 27;
    public static final long RETENTION_MILLIS = TimeUnit.DAYS.toMillis(7);

    private final UUID matchId;
    private final long startedAt;
    private final long endedAt;
    private final String kitId;
    private final String kitName;
    private final String mapName;
    private final EloChange eloChange;
    private final boolean ranked;
    private final int winnerTeam;
    private final String endReason;
    private final List<List<UUID>> teams;
    private final Map<UUID, PostMatchPlayer> players;

    public MatchHistoryRecord(Match match) {
        matchId = match.getHistoryId();
        endedAt = match.getEndedAt().getTime();
        startedAt = match.getStartedAt() == null ? endedAt : match.getStartedAt().getTime();
        kitId = match.getKitType().getId();
        kitName = match.getKitType().getDisplayName();
        mapName = match.getArena() == null ? null : match.getArena().getSchematic();
        eloChange = match.getEloChange() == null ? null : new EloChange(match.getEloChange());
        ranked = match.isRanked();
        winnerTeam = match.getTeams().indexOf(match.getWinner());
        endReason = match.getEndReason().name();
        List<List<UUID>> teamCopy = new ArrayList<>();
        Map<UUID, PostMatchPlayer> snapshots = match.getPostMatchPlayers();
        Map<UUID, PostMatchPlayer> playerCopy = new LinkedHashMap<>();
        for (MatchTeam team : match.getTeams()) {
            List<UUID> members = new ArrayList<>(team.getAllMembers());
            members.sort(Comparator.comparing(UUID::toString));
            teamCopy.add(Collections.unmodifiableList(members));
            for (UUID member : members) {
                PostMatchPlayer snapshot = snapshots.get(member);
                if (snapshot != null) playerCopy.put(member, snapshot);
            }
        }
        teams = Collections.unmodifiableList(teamCopy);
        players = Collections.unmodifiableMap(playerCopy);
    }

    public long getExpiresAt() { return endedAt + RETENTION_MILLIS; }

    /** Numbers only: supports both individual and team Elo without retaining a live calculator. */
    @Getter
    public static final class EloChange {
        private final int winnerOld, winnerGain, winnerNew;
        private final int loserOld, loserGain, loserNew;

        EloChange(EloCalculator.Result result) {
            winnerOld = result.getWinnerOld(); winnerGain = result.getWinnerGain(); winnerNew = result.getWinnerNew();
            loserOld = result.getLoserOld(); loserGain = result.getLoserGain(); loserNew = result.getLoserNew();
        }
    }

    public String name(UUID player) {
        PostMatchPlayer snapshot = players.get(player);
        return snapshot == null ? player.toString().substring(0, 8) : snapshot.getLastUsername();
    }

    public String description() {
        List<String> names = new ArrayList<>();
        for (List<UUID> team : teams) {
            List<String> members = new ArrayList<>();
            for (UUID member : team) members.add(name(member));
            names.add(String.join(", ", members));
        }
        return String.join(" vs ", names);
    }

    public String result(UUID viewer) {
        if (winnerTeam < 0) return "平局";
        return teams.get(winnerTeam).contains(viewer) ? "胜利" : "战败";
    }

    public UUID nextPlayer(UUID current) {
        List<UUID> ids = new ArrayList<>(players.keySet());
        return ids.isEmpty() ? null : ids.get((ids.indexOf(current) + 1) % ids.size());
    }
}
