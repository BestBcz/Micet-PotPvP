package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import eu.bcz.micetpvp.match.MatchTeam;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks a match while its MineralBot players are joining one at a time.
 * Human participants are fixed when the request starts; bot UUIDs are appended
 * to {@code botTeamIndex} only after every requested bot has connected.
 */
public final class PendingBotMatch {

    private final UUID ownerUuid;
    private final String kitTypeId;
    private final BotDifficulty difficulty;
    private final int latencyMillis;
    private final List<Set<UUID>> baseTeams;
    private final int botTeamIndex;
    private final int expectedBotCount;
    private final boolean requeueAllowed;
    private final String displayName;
    private final Map<UUID, PendingBotDuel> connectedBots = new LinkedHashMap<>();

    private String currentRequestToken;

    PendingBotMatch(UUID ownerUuid, String kitTypeId, BotDifficulty difficulty, int latencyMillis,
            List<? extends Collection<UUID>> baseTeams, int botTeamIndex, int expectedBotCount,
            boolean requeueAllowed, String displayName) {
        this.ownerUuid = ownerUuid;
        this.kitTypeId = kitTypeId;
        this.difficulty = difficulty;
        this.latencyMillis = latencyMillis;
        this.botTeamIndex = botTeamIndex;
        this.expectedBotCount = expectedBotCount;
        this.requeueAllowed = requeueAllowed;
        this.displayName = displayName;

        List<Set<UUID>> copiedTeams = new ArrayList<>();
        for (Collection<UUID> team : baseTeams) {
            copiedTeams.add(ImmutableSet.copyOf(team));
        }
        this.baseTeams = ImmutableList.copyOf(copiedTeams);
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public String getKitTypeId() {
        return kitTypeId;
    }

    public BotDifficulty getDifficulty() {
        return difficulty;
    }

    public int getLatencyMillis() {
        return latencyMillis;
    }

    public int getExpectedBotCount() {
        return expectedBotCount;
    }

    public boolean isRequeueAllowed() {
        return requeueAllowed;
    }

    public String getDisplayName() {
        return displayName;
    }

    public synchronized int getConnectedBotCount() {
        return connectedBots.size();
    }

    public synchronized boolean isComplete() {
        return connectedBots.size() >= expectedBotCount;
    }

    public synchronized void setCurrentRequestToken(String requestToken) {
        this.currentRequestToken = requestToken;
    }

    public synchronized boolean matchesCurrentRequest(PendingBotDuel pendingDuel) {
        return pendingDuel != null
                && ownerUuid.equals(pendingDuel.getPlayerUuid())
                && currentRequestToken != null
                && currentRequestToken.equalsIgnoreCase(pendingDuel.getRequestToken());
    }

    public synchronized boolean addConnectedBot(UUID botUuid, PendingBotDuel request) {
        if (isComplete() || connectedBots.containsKey(botUuid) || !matchesCurrentRequest(request)) {
            return false;
        }
        connectedBots.put(botUuid, request);
        currentRequestToken = null;
        return true;
    }

    public synchronized Set<UUID> getConnectedBots() {
        return ImmutableSet.copyOf(connectedBots.keySet());
    }

    public synchronized PendingBotDuel getBotRequest(UUID botUuid) {
        return connectedBots.get(botUuid);
    }

    public synchronized boolean containsRequestToken(String requestToken) {
        if (requestToken == null) {
            return false;
        }
        if (currentRequestToken != null && currentRequestToken.equalsIgnoreCase(requestToken)) {
            return true;
        }
        for (PendingBotDuel request : connectedBots.values()) {
            if (request.getRequestToken().equalsIgnoreCase(requestToken)) {
                return true;
            }
        }
        return false;
    }

    public boolean containsParticipant(UUID uuid) {
        if (ownerUuid.equals(uuid)) {
            return true;
        }
        for (Set<UUID> team : baseTeams) {
            if (team.contains(uuid)) {
                return true;
            }
        }
        return false;
    }

    public synchronized List<MatchTeam> buildTeams() {
        List<MatchTeam> teams = new ArrayList<>();
        for (int index = 0; index < baseTeams.size(); index++) {
            Set<UUID> members = new LinkedHashSet<>(baseTeams.get(index));
            if (index == botTeamIndex) {
                members.addAll(connectedBots.keySet());
            }
            teams.add(new MatchTeam(members));
        }
        return teams;
    }
}
