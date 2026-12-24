package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import java.util.*;
import lombok.Getter;

/** Immutable creation-time identity. Never persisted with a match. */
@Getter
public final class MatchContext {
    public static final MatchContext GENERIC = new MatchContext(MatchKind.GENERIC);
    private final MatchKind kind;
    private final Set<String> mapRange;
    private final Map<UUID, Set<UUID>> rosters;
    private final Map<UUID, Long> rosterVersions;
    private final List<List<UUID>> humanTeams;
    private final BotDifficulty difficulty;
    private final int latencyMillis, botCount, botTeamIndex;
    private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
    private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;
    private final UUID tournamentSessionId;

    public MatchContext(MatchKind kind, Party... parties) {
        this(kind, Collections.emptyList(), null, 0, 0, -1, parties);
    }

    public MatchContext(MatchKind kind, List<? extends Collection<UUID>> teams,
            BotDifficulty difficulty, int latencyMillis, int botCount, int botTeamIndex, Party... parties) {
        this.mapRange = null;
        this.kind = kind;
        Map<UUID, Set<UUID>> snapshots = new LinkedHashMap<>();
        Map<UUID, Long> versions = new LinkedHashMap<>();
        for (Party party : parties) {
            snapshots.put(party.getPartyId(), Collections.unmodifiableSet(new LinkedHashSet<>(party.getMembers())));
            versions.put(party.getPartyId(), party.getRosterVersion());
        }
        rosters = Collections.unmodifiableMap(snapshots);
        rosterVersions = Collections.unmodifiableMap(versions);
        List<List<UUID>> copy = new ArrayList<>();
        for (Collection<UUID> team : teams) copy.add(Collections.unmodifiableList(new ArrayList<>(team)));
        humanTeams = Collections.unmodifiableList(copy);
        this.difficulty = difficulty;
        this.latencyMillis = latencyMillis;
        this.botCount = botCount;
        this.botTeamIndex = botTeamIndex;
        this.kbSelection = null;
        this.buildUhcMode = eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL;
        this.tournamentSessionId = null;
    }

    private MatchContext(MatchContext source, Set<String> range) {
        kind = source.kind; rosters = source.rosters; rosterVersions = source.rosterVersions;
        humanTeams = source.humanTeams; difficulty = source.difficulty; latencyMillis = source.latencyMillis;
        botCount = source.botCount; botTeamIndex = source.botTeamIndex;
        mapRange = eu.bcz.micetpvp.preference.PlayerPreferences.snapshot(range);
        kbSelection = source.kbSelection;
        buildUhcMode = source.buildUhcMode;
        tournamentSessionId = source.tournamentSessionId;
    }
    public MatchContext withMapRange(Set<String> range) { return new MatchContext(this, range); }

    private MatchContext(MatchContext source, eu.bcz.micetpvp.nomisplace.KbSelection selection) {
        kind = source.kind; rosters = source.rosters; rosterVersions = source.rosterVersions;
        humanTeams = source.humanTeams; difficulty = source.difficulty; latencyMillis = source.latencyMillis;
        botCount = source.botCount; botTeamIndex = source.botTeamIndex; mapRange = source.mapRange;
        kbSelection = selection;
        buildUhcMode = source.buildUhcMode;
        tournamentSessionId = source.tournamentSessionId;
    }
    public MatchContext withKbSelection(eu.bcz.micetpvp.nomisplace.KbSelection selection) {
        return new MatchContext(this, selection);
    }

    private MatchContext(MatchContext source, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        kind = source.kind; rosters = source.rosters; rosterVersions = source.rosterVersions;
        humanTeams = source.humanTeams; difficulty = source.difficulty; latencyMillis = source.latencyMillis;
        botCount = source.botCount; botTeamIndex = source.botTeamIndex; mapRange = source.mapRange;
        kbSelection = source.kbSelection;
        buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
        tournamentSessionId = source.tournamentSessionId;
    }

    public MatchContext withBuildUhcMode(eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        return new MatchContext(this, mode);
    }

    private MatchContext(MatchContext source, UUID tournamentSessionId) {
        kind = source.kind; rosters = source.rosters; rosterVersions = source.rosterVersions;
        humanTeams = source.humanTeams; difficulty = source.difficulty; latencyMillis = source.latencyMillis;
        botCount = source.botCount; botTeamIndex = source.botTeamIndex; mapRange = source.mapRange;
        kbSelection = source.kbSelection;
        buildUhcMode = source.buildUhcMode;
        this.tournamentSessionId = tournamentSessionId;
    }

    public MatchContext withTournamentSessionId(UUID tournamentSessionId) {
        return new MatchContext(this, tournamentSessionId);
    }

    public boolean matchesParty(Party party) {
        return party != null && rosters.containsKey(party.getPartyId())
                && rosters.get(party.getPartyId()).equals(party.getMembers())
                && rosterVersions.get(party.getPartyId()) == party.getRosterVersion();
    }

    public boolean isBotParticipant(UUID uuid) {
        if (!isBotMatch()) return false;
        for (List<UUID> team : humanTeams) if (team.contains(uuid)) return false;
        return true;
    }

    public boolean isPartyFfa() { return kind == MatchKind.PARTY_FFA; }
    public boolean isPartyReplayable() { return !rosters.isEmpty(); }
    public boolean isBotMatch() { return kind == MatchKind.BOT_DUEL || botCount > 0; }
    public boolean isTournamentMatch() { return kind == MatchKind.TOURNAMENT; }
}
