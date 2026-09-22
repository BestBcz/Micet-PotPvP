package eu.bcz.micetpvp.party.replay;

import eu.bcz.micetpvp.match.*;
import java.time.Instant;
import java.util.*;
import lombok.Getter;

@Getter
public final class PartyReplayData {
    private final UUID sourceMatchHistoryId;
    private final MatchContext context;
    private final String kitTypeId;
    private final Instant expiresAt = Instant.now().plusSeconds(30);
    private final List<List<UUID>> teams;
    private UUID requestedByPartyId;

    public PartyReplayData(Match match) {
        sourceMatchHistoryId = match.getHistoryId();
        context = match.getContext();
        kitTypeId = match.getKitType().getId();
        List<List<UUID>> copy = new ArrayList<>();
        for (MatchTeam team : match.getTeams())
            copy.add(Collections.unmodifiableList(new ArrayList<>(team.getAllMembers())));
        teams = Collections.unmodifiableList(copy);
    }

    public boolean isExpired() { return !Instant.now().isBefore(expiresAt); }
    public void request(UUID partyId) { requestedByPartyId = partyId; }
}
