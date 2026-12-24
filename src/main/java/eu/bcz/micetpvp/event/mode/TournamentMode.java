package eu.bcz.micetpvp.event.mode;

import com.google.common.collect.ImmutableList;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventConfig;
import eu.bcz.micetpvp.event.EventMode;
import eu.bcz.micetpvp.event.EventNotifier;
import eu.bcz.micetpvp.event.EventOptions;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.event.mode.TournamentPairingStrategy.MatchPairing;
import eu.bcz.micetpvp.event.mode.TournamentPairingStrategy.PairResult;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchKind;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.party.event.PartyDisbandEvent;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Unified Tournament mode supporting both Public server tournaments and Party-private tournaments.
 * Uses real MatchHandler matches tagged with MatchKind.TOURNAMENT, random-shuffle anti-consecutive
 * bye pairing, synchronized round launches, bye auto-spectating, and graceful Option-B cancellation.
 */
public final class TournamentMode implements EventMode {

    public enum Stage {
        WAITING_FOR_TEAMS,
        COUNTDOWN,
        IN_PROGRESS,
        CANCELLING,
        FINISHED
    }

    @FunctionalInterface
    public interface MatchLauncher {
        Match launch(List<MatchTeam> teams, KitType kit, MatchContext context);
    }

    private final Random random;
    private MatchLauncher matchLauncher;

    private final List<EventTeam> activeTeams = new ArrayList<>();
    private final List<EventTeam> eliminatedTeams = new ArrayList<>();
    private final Set<UUID> allInvolvedPlayers = new LinkedHashSet<>();

    // Used during Party 2v2 PAIRING phase before teams are finalized.
    private final Map<UUID, UUID> partyDuoInvites = new HashMap<>();
    private final List<EventTeam> prePairedPartyTeams = new ArrayList<>();

    private final List<Match> currentRoundMatches = new ArrayList<>();
    private final Map<Match, MatchPairing> matchPairings = new IdentityHashMap<>();
    private final List<MatchPairing> pendingPairings = new ArrayList<>();

    private Stage stage = Stage.WAITING_FOR_TEAMS;
    private int currentRound = -1;
    private int countdownSeconds;
    private int recruitBroadcastTickCounter;
    private long roundStartedAt;
    private long pendingSinceMillis;

    public TournamentMode() {
        this(new Random());
    }

    public TournamentMode(Random random) {
        this.random = random == null ? new Random() : random;
    }

    public void setMatchLauncher(MatchLauncher matchLauncher) {
        this.matchLauncher = matchLauncher;
    }

    @Override
    public EventType getType() {
        return EventType.TOURNAMENT;
    }

    @Override
    public int getMinPlayers(EventOptions options) {
        return Math.max(2, options.getTeamSize() * 2);
    }

    @Override
    public boolean canStart(EventSession session) {
        if (session.getScope() == EventScope.PARTY) {
            return session.getParticipants().size() >= getMinPlayers(session.getOptions());
        }
        return activeTeams.size() >= 2;
    }

    @Override
    public void onRecruitingStart(EventSession session) {
        stage = Stage.WAITING_FOR_TEAMS;
        currentRound = -1;
        countdownSeconds = session.getManager().getConfig().getTournamentRoundCountdownSeconds();
        recruitBroadcastTickCounter = 0;

        if (session.getScope() == EventScope.PUBLIC) {
            broadcastRecruitInvite(session);
        }
    }

    /** Called for PARTY-scoped tournaments once participants are assembled (and optionally duo-paired). */
    @Override
    public void onStart(EventSession session) {
        if (session.getScope() == EventScope.PARTY) {
            buildPartyTeams(session);
            if (activeTeams.size() < 2) {
                session.sendLocalized("event.not-enough-players", session.getType().getId());
                session.end();
                return;
            }
            currentRound = 0;
            countdownSeconds = 5;
            stage = Stage.COUNTDOWN;
            session.setState(EventState.RUNNING);
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-countdown-start", countdownSeconds);
        }
    }

    private void buildPartyTeams(EventSession session) {
        activeTeams.clear();
        Set<UUID> participants = session.getParticipants();
        allInvolvedPlayers.addAll(participants);

        if (session.getOptions().getTeamSize() == 2) {
            Set<UUID> assigned = new HashSet<>();
            for (EventTeam paired : prePairedPartyTeams) {
                boolean valid = paired.size() == 2;
                for (UUID member : paired.getMembers()) {
                    if (!participants.contains(member)) {
                        valid = false;
                        break;
                    }
                }
                if (valid) {
                    activeTeams.add(paired);
                    assigned.addAll(paired.getMembers());
                }
            }
            List<UUID> remaining = new ArrayList<>();
            for (UUID member : participants) {
                if (!assigned.contains(member)) {
                    remaining.add(member);
                }
            }
            Collections.shuffle(remaining, random);
            int i = 0;
            while (i + 1 < remaining.size()) {
                UUID a = remaining.get(i++);
                UUID b = remaining.get(i++);
                activeTeams.add(new EventTeam(a, b));
                Player pa = Bukkit.getPlayer(a);
                Player pb = Bukkit.getPlayer(b);
                if (pa != null && pb != null) {
                    MenuText.send(pa, "event.team-auto-paired", pb.getName());
                    MenuText.send(pb, "event.team-auto-paired", pa.getName());
                }
            }
            if (i < remaining.size()) {
                activeTeams.add(new EventTeam(remaining.get(i)));
            }
        } else if (session.getOptions().getTeamSize() > 2) {
            List<UUID> shuffled = new ArrayList<>(participants);
            Collections.shuffle(shuffled, random);
            int size = session.getOptions().getTeamSize();
            for (int i = 0; i < shuffled.size(); i += size) {
                List<UUID> chunk = shuffled.subList(i, Math.min(shuffled.size(), i + size));
                if (!chunk.isEmpty()) {
                    activeTeams.add(new EventTeam(chunk));
                }
            }
        } else {
            for (UUID member : participants) {
                activeTeams.add(new EventTeam(member));
            }
        }
        prePairedPartyTeams.clear();
        partyDuoInvites.clear();
    }

    // -------------------------------------------------------------------------
    // Public Recruitment & Joining
    // -------------------------------------------------------------------------

    public boolean tryJoinPublic(EventSession session, Player sender) {
        if (session.getScope() != EventScope.PUBLIC) {
            return false;
        }
        boolean lateJoin = false;
        if (stage == Stage.WAITING_FOR_TEAMS) {
            lateJoin = false;
        } else if (stage == Stage.COUNTDOWN && currentRound == 0) {
            if (!sender.isOp()
                    && !sender.hasPermission(EventType.ADMIN_PERMISSION)
                    && !sender.hasPermission(EventType.LATE_JOIN_PERMISSION)) {
                MenuText.send(sender, "event.cannot-join-state");
                return false;
            }
            lateJoin = true;
        } else {
            MenuText.send(sender, "event.cannot-join-state");
            return false;
        }

        int requiredSize = session.getOptions().getTeamSize();
        MicetPvP plugin = session.getManager().getPlugin();
        PartyHandler partyHandler = plugin == null ? null : plugin.getPartyHandler();
        QueueHandler queueHandler = plugin == null ? null : plugin.getQueueHandler();
        Party senderParty = partyHandler == null ? null : partyHandler.getParty(sender);

        EventTeam newTeam;
        if (requiredSize == 1) {
            // Solo players do NOT need a forced Party!
            if (senderParty != null && senderParty.getMembers().size() > 1) {
                MenuText.send(sender, "event.tournament-join-wrong-size", 1);
                return false;
            }
            if (!MicetPvPValidation.canJoinPublicEvent(sender)) {
                return false;
            }
            if (containsMember(sender.getUniqueId())) {
                MenuText.send(sender, "event.already-in-event");
                return false;
            }
            UUID partyId = senderParty == null ? null : senderParty.getPartyId();
            newTeam = new EventTeam(partyId, Collections.singleton(sender.getUniqueId()));
        } else {
            if (senderParty == null) {
                MenuText.send(sender, "event.tournament-join-need-party", requiredSize);
                return false;
            }
            if (!senderParty.isLeader(sender.getUniqueId())) {
                MenuText.send(sender, "event.tournament-join-leader-only");
                return false;
            }
            if (containsParty(senderParty)) {
                MenuText.send(sender, "event.already-in-event");
                return false;
            }
            if (senderParty.getMembers().size() != requiredSize) {
                MenuText.send(sender, "event.tournament-join-wrong-size", requiredSize);
                return false;
            }
            if (queueHandler != null && queueHandler.getQueueEntry(senderParty) != null) {
                MenuText.send(sender, "event.tournament-join-members-queued", senderParty.getMembers().size());
                return false;
            }

            int notInLobby = 0;
            int queued = 0;
            for (UUID memberId : senderParty.getMembers()) {
                Player member = Bukkit.getPlayer(memberId);
                if (member == null || !member.isOnline()
                        || (plugin != null && plugin.getLobbyHandler() != null
                        && !plugin.getLobbyHandler().isInLobby(member))
                        || session.getManager().isInAnyEvent(memberId)) {
                    notInLobby++;
                }
                if (queueHandler != null && queueHandler.getQueueEntry(memberId) != null) {
                    queued++;
                }
            }
            if (notInLobby > 0) {
                MenuText.send(sender, "event.tournament-join-members-not-lobby", notInLobby);
                return false;
            }
            if (queued > 0) {
                MenuText.send(sender, "event.tournament-join-members-queued", queued);
                return false;
            }
            newTeam = new EventTeam(senderParty.getPartyId(), senderParty.getMembers());
        }

        addTeam(session, newTeam, lateJoin);
        return true;
    }

    public void addTeam(EventSession session, EventTeam team, boolean lateJoin) {
        activeTeams.add(team);
        for (UUID member : team.getMembers()) {
            allInvolvedPlayers.add(member);
            session.registerParticipantInternal(member);
        }

        String key = lateJoin ? "event.tournament-joined-late" : "event.tournament-joined";
        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers, key,
                team.getDisplayName(), activeTeams.size(), session.getOptions().getRequiredTeams());

        if (stage == Stage.WAITING_FOR_TEAMS && activeTeams.size() >= session.getOptions().getRequiredTeams()) {
            beginInitialCountdown(session);
        }
        session.getManager().refreshNpcHologramIfRelevant(session);
    }

    public boolean forceStart(EventSession session) {
        if (stage != Stage.WAITING_FOR_TEAMS) {
            return false;
        }
        if (activeTeams.size() < 2) {
            return false;
        }
        beginInitialCountdown(session);
        return true;
    }

    private void beginInitialCountdown(EventSession session) {
        currentRound = 0;
        countdownSeconds = session.getManager().getConfig().getTournamentRoundCountdownSeconds();
        stage = Stage.COUNTDOWN;
        session.setState(EventState.RUNNING);
        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                "event.tournament-late-join-notice");
        session.getManager().refreshNpcHologramIfRelevant(session);
    }

    // -------------------------------------------------------------------------
    // 1-Second Tick Loop (Countdown, Broadcasts, Pending Arena Retry)
    // -------------------------------------------------------------------------

    @Override
    public void onTick(EventSession session) {
        if (stage == Stage.FINISHED || session.getState() == EventState.ENDED) {
            return;
        }

        if (stage == Stage.WAITING_FOR_TEAMS) {
            pruneDisconnectedTeams(session);
            if (session.getScope() == EventScope.PUBLIC) {
                int interval = session.getManager().getConfig().getTournamentBroadcastIntervalSeconds();
                if (++recruitBroadcastTickCounter >= interval) {
                    recruitBroadcastTickCounter = 0;
                    broadcastRecruitInvite(session);
                }
            }
            return;
        }

        if (stage == Stage.COUNTDOWN) {
            pruneDisconnectedTeams(session);
            if (activeTeams.size() <= 1) {
                settleTournamentEnd(session);
                return;
            }
            if (countdownSeconds > 0) {
                if (shouldAnnounceCountdown(countdownSeconds)) {
                    if (currentRound == 0) {
                        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                                "event.tournament-countdown-start", countdownSeconds);
                    } else {
                        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                                "event.tournament-countdown-round", currentRound + 1, countdownSeconds);
                    }
                }
                countdownSeconds--;
                return;
            }
            startNextRound(session);
            return;
        }

        if (stage == Stage.IN_PROGRESS || stage == Stage.CANCELLING) {
            if (!pendingPairings.isEmpty() && stage == Stage.IN_PROGRESS) {
                dispatchPendingPairings(session);
                if (!pendingPairings.isEmpty() && currentRoundMatches.isEmpty() && pendingSinceMillis > 0L) {
                    long elapsedSeconds = TimeUnit.MILLISECONDS.toSeconds(
                            System.currentTimeMillis() - pendingSinceMillis);
                    if (elapsedSeconds >= session.getManager().getConfig().getTournamentArenaWaitTimeoutSeconds()) {
                        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                                "event.tournament-arena-timeout");
                        stage = Stage.FINISHED;
                        session.end();
                        return;
                    }
                }
            }
            // Safety reconciliation if a match terminated without firing listener (e.g. direct test).
            Iterator<Match> it = currentRoundMatches.iterator();
            boolean removedAny = false;
            while (it.hasNext()) {
                Match match = it.next();
                if (match == null || match.getState() == MatchState.TERMINATED) {
                    it.remove();
                    if (match != null) {
                        settleMatchResult(session, match);
                    }
                    removedAny = true;
                }
            }
            if (removedAny) {
                if (stage == Stage.IN_PROGRESS) {
                    dispatchPendingPairings(session);
                }
                checkRoundCompletion(session);
            }
        }
    }

    private void startNextRound(EventSession session) {
        KitType kit = session.getOptions().resolveKitType();
        if (kit == null || !NoMisplaceKb.validate(kit, session.getOptions().getKbSelection(), null)) {
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-kb-missing");
            stage = Stage.FINISHED;
            session.end();
            return;
        }

        pruneDisconnectedTeams(session);
        if (activeTeams.size() <= 1) {
            settleTournamentEnd(session);
            return;
        }

        currentRound++;
        stage = Stage.IN_PROGRESS;
        roundStartedAt = System.currentTimeMillis();
        currentRoundMatches.clear();
        matchPairings.clear();
        pendingPairings.clear();
        pendingSinceMillis = 0L;

        PairResult paired = TournamentPairingStrategy.pairRound(activeTeams, currentRound, random);
        pendingPairings.addAll(paired.getPairings());

        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                "event.tournament-round-begun", currentRound);

        dispatchPendingPairings(session);

        // Auto-spectate bye team into a random live match of this round!
        if (paired.getByeTeam() != null) {
            TournamentSpectatorController.attachByeTeam(session, paired.getByeTeam(), currentRoundMatches, random);
        }

        session.getManager().refreshNpcHologramIfRelevant(session);
        checkRoundCompletion(session);
    }

    private void dispatchPendingPairings(EventSession session) {
        if (pendingPairings.isEmpty()) {
            return;
        }
        MicetPvP plugin = session.getManager().getPlugin();
        MatchHandler matchHandler = plugin == null ? null : plugin.getMatchHandler();
        KitType kit = session.getOptions().resolveKitType();
        if ((matchLauncher == null && matchHandler == null) || kit == null) {
            return;
        }

        MatchContext context = new MatchContext(MatchKind.TOURNAMENT)
                .withTournamentSessionId(session.getSessionUuid())
                .withKbSelection(session.getOptions().getKbSelection())
                .withBuildUhcMode(session.getOptions().getBuildUhcMode());

        boolean firstWaitNotice = (pendingSinceMillis == 0L);
        Iterator<MatchPairing> it = pendingPairings.iterator();
        while (it.hasNext()) {
            MatchPairing pairing = it.next();
            boolean firstAlive = isTeamReady(pairing.getFirst());
            boolean secondAlive = isTeamReady(pairing.getSecond());
            if (!firstAlive || !secondAlive) {
                it.remove();
                if (!firstAlive && secondAlive) {
                    eliminateTeam(session, pairing.getFirst());
                } else if (!secondAlive && firstAlive) {
                    eliminateTeam(session, pairing.getSecond());
                } else {
                    eliminateTeam(session, pairing.getFirst());
                    eliminateTeam(session, pairing.getSecond());
                }
                continue;
            }

            // Detach any member who was spectating a previous round / bye match before starting!
            for (Player player : pairing.getFirst().getOnlinePlayers()) {
                TournamentSpectatorController.detachIfSpectating(player);
            }
            for (Player player : pairing.getSecond().getOnlinePlayers()) {
                TournamentSpectatorController.detachIfSpectating(player);
            }

            Match started = null;
            try {
                List<MatchTeam> matchTeams = ImmutableList.of(
                        new MatchTeam(pairing.getFirst().getMembers()),
                        new MatchTeam(pairing.getSecond().getMembers()));
                started = matchLauncher != null
                        ? matchLauncher.launch(matchTeams, kit, context)
                        : matchHandler.startMatch(matchTeams, kit, false, false, context);
            } catch (IllegalArgumentException ignored) {
                // Retry or handle next tick if transient state conflict occurred.
            }

            if (started != null) {
                it.remove();
                currentRoundMatches.add(started);
                matchPairings.put(started, pairing);
            } else if (firstWaitNotice) {
                EventNotifier.sendToMembers(pairing.getFirst().getMembers(), "event.tournament-arena-pending");
                EventNotifier.sendToMembers(pairing.getSecond().getMembers(), "event.tournament-arena-pending");
            }
        }

        if (!pendingPairings.isEmpty()) {
            if (pendingSinceMillis == 0L) {
                pendingSinceMillis = System.currentTimeMillis();
            }
        } else {
            pendingSinceMillis = 0L;
        }
    }

    // -------------------------------------------------------------------------
    // Match & Party Event Hooks
    // -------------------------------------------------------------------------

    @Override
    public void onMatchTerminate(EventSession session, MatchTerminateEvent event) {
        Match match = event.getMatch();
        if (match == null) {
            return;
        }
        if (!currentRoundMatches.remove(match)) {
            return;
        }
        settleMatchResult(session, match);
        if (stage == Stage.IN_PROGRESS) {
            dispatchPendingPairings(session);
        }
        checkRoundCompletion(session);
    }

    private void settleMatchResult(EventSession session, Match match) {
        MatchPairing pairing = matchPairings.remove(match);
        if (pairing == null) {
            return;
        }
        MatchTeam winnerTeam = match.getWinner();
        if (winnerTeam == null) {
            // Duration-limit draw: keep both teams active to be re-paired next round.
            return;
        }
        EventTeam first = pairing.getFirst();
        EventTeam second = pairing.getSecond();
        boolean firstWon = false;
        for (UUID member : winnerTeam.getAllMembers()) {
            if (first.contains(member)) {
                firstWon = true;
                break;
            }
        }
        EventTeam loser = firstWon ? second : first;
        eliminateTeam(session, loser);
    }

    private void eliminateTeam(EventSession session, EventTeam loser) {
        if (loser == null || !activeTeams.remove(loser)) {
            return;
        }
        if (!eliminatedTeams.contains(loser)) {
            eliminatedTeams.add(loser);
        }
        for (UUID member : loser.getMembers()) {
            session.unregisterPlayerInternal(member);
        }
        EventNotifier.broadcastTournamentElimination(session, loser.getMembers(), allInvolvedPlayers,
                "event.tournament-eliminated", loser.getDisplayName(), activeTeams.size());
        session.getManager().refreshNpcHologramIfRelevant(session);
    }

    private void checkRoundCompletion(EventSession session) {
        if (stage != Stage.IN_PROGRESS && stage != Stage.CANCELLING) {
            return;
        }
        if (!currentRoundMatches.isEmpty() || !pendingPairings.isEmpty()) {
            return;
        }
        if (stage == Stage.CANCELLING) {
            // Option B: ongoing matches finished naturally -> stop tournament without declaring champion.
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-finished-after-cancel");
            stage = Stage.FINISHED;
            session.end();
            return;
        }
        if (activeTeams.size() <= 1) {
            settleTournamentEnd(session);
            return;
        }

        // Advance to countdown for next round.
        EventConfig config = session.getManager().getConfig();
        countdownSeconds = session.getScope() == EventScope.PARTY
                ? Math.min(10, config.getTournamentRoundCountdownSeconds())
                : config.getTournamentRoundCountdownSeconds();
        stage = Stage.COUNTDOWN;
        session.getManager().refreshNpcHologramIfRelevant(session);
    }

    private void settleTournamentEnd(EventSession session) {
        if (stage == Stage.FINISHED) {
            return;
        }
        if (activeTeams.size() == 1) {
            EventTeam winner = activeTeams.get(0);
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-winner", winner.getDisplayName());
        } else if (!eliminatedTeams.isEmpty()) {
            EventTeam lastOut = eliminatedTeams.get(eliminatedTeams.size() - 1);
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-forfeit-winner", lastOut.getDisplayName());
        }
        stage = Stage.FINISHED;
        session.end();
    }

    @Override
    public boolean onCancelRequested(EventSession session, CommandSender sender) {
        if (stage == Stage.CANCELLING) {
            return true;
        }
        // Option B: if matches are already underway, cancel further rounds & let current matches finish.
        if (stage == Stage.IN_PROGRESS && !currentRoundMatches.isEmpty()) {
            pendingPairings.clear();
            pendingSinceMillis = 0L;
            stage = Stage.CANCELLING;
            session.setState(EventState.CANCELLING);
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-cancelled-after-round");
            return true;
        }
        EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                "event.tournament-cancelled-now");
        stage = Stage.FINISHED;
        return false;
    }

    @Override
    public void onParticipantLeave(EventSession session, UUID playerId, boolean disconnected) {
        partyDuoInvites.remove(playerId);
        partyDuoInvites.values().removeIf(playerId::equals);

        EventTeam team = findActiveTeam(playerId);
        if (team == null) {
            return;
        }
        if (stage == Stage.WAITING_FOR_TEAMS || stage == Stage.COUNTDOWN) {
            removeTeamBeforeMatch(session, team);
            return;
        }
        // If not currently fighting a match (e.g., bye or pending), forfeit team cleanly.
        if (!isTeamInLiveMatch(team) && !team.hasAnyOnlineMember()) {
            eliminateTeam(session, team);
            checkRoundCompletion(session);
        }
    }

    @Override
    public void onPartyDisband(EventSession session, PartyDisbandEvent event) {
        Party party = event.getParty();
        if (party == null) {
            return;
        }
        if (session.getScope() == EventScope.PARTY && party.getPartyId().equals(session.getPartyId())) {
            if (stage == Stage.IN_PROGRESS && !currentRoundMatches.isEmpty()) {
                pendingPairings.clear();
                stage = Stage.CANCELLING;
                session.setState(EventState.CANCELLING);
            } else {
                stage = Stage.FINISHED;
                session.end();
            }
            return;
        }
        handlePublicPartyChange(session, party);
    }

    @Override
    public void onPartyMemberRemoved(EventSession session, Party party, UUID memberId) {
        if (party == null) {
            return;
        }
        if (session.getScope() == EventScope.PUBLIC) {
            handlePublicPartyChange(session, party);
        }
    }

    private void handlePublicPartyChange(EventSession session, Party party) {
        if (session.getOptions().getTeamSize() < 2) {
            return;
        }
        EventTeam affected = findTeamByParty(party.getPartyId());
        if (affected == null) {
            return;
        }
        // If team is mid-match, let the match finish; otherwise enforce strict teamSize and remove.
        if (!isTeamInLiveMatch(affected)) {
            EventNotifier.broadcastTournamentAnnouncement(session, allInvolvedPlayers,
                    "event.tournament-party-forfeited", affected.getDisplayName());
            removeTeamBeforeMatch(session, affected);
            if (stage == Stage.IN_PROGRESS || stage == Stage.CANCELLING) {
                checkRoundCompletion(session);
            }
        }
    }

    private void removeTeamBeforeMatch(EventSession session, EventTeam team) {
        activeTeams.remove(team);
        for (UUID member : team.getMembers()) {
            session.unregisterPlayerInternal(member);
        }
        session.getManager().refreshNpcHologramIfRelevant(session);
    }

    @Override
    public void onInteractEntity(EventSession session, PlayerInteractEntityEvent event) {
        // Support 2v2 right-click teammate selection during Party Tournament PAIRING phase.
        if (session.getScope() != EventScope.PARTY
                || session.getState() != EventState.PAIRING
                || !session.getOptions().isDuos()
                || !(event.getRightClicked() instanceof Player)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getItemInHand() != null && player.getItemInHand().getType() != Material.AIR) {
            return;
        }
        Player clicked = (Player) event.getRightClicked();
        UUID playerId = player.getUniqueId();
        UUID clickedId = clicked.getUniqueId();
        if (!session.isParticipant(playerId) || !session.isParticipant(clickedId)) {
            return;
        }
        if (isPrePaired(playerId)) {
            MenuText.send(player, "event.team-already-in");
            return;
        }
        if (isPrePaired(clickedId)) {
            MenuText.send(player, "event.team-target-already-in", clicked.getName());
            return;
        }
        if (clickedId.equals(partyDuoInvites.get(playerId))) {
            MenuText.send(player, "event.team-invite-already-sent", clicked.getName());
            return;
        }
        if (playerId.equals(partyDuoInvites.get(clickedId))) {
            partyDuoInvites.remove(playerId);
            partyDuoInvites.remove(clickedId);
            prePairedPartyTeams.add(new EventTeam(playerId, clickedId));
            MenuText.send(player, "event.team-joined", clicked.getName());
            MenuText.send(clicked, "event.team-joined", player.getName());
            return;
        }
        partyDuoInvites.put(playerId, clickedId);
        MenuText.send(player, "event.team-invite-sent", clicked.getName());
        MenuText.send(clicked, "event.team-invite-received", player.getName());
    }

    private boolean isPrePaired(UUID uuid) {
        for (EventTeam team : prePairedPartyTeams) {
            if (team.contains(uuid)) {
                return true;
            }
        }
        return false;
    }

    public boolean spectateRandomMatch(EventSession session, Player player) {
        return TournamentSpectatorController.spectateRandom(session, player, currentRoundMatches, null, random);
    }

    public boolean switchToNextMatch(EventSession session, Player player, Match current) {
        return TournamentSpectatorController.spectateRandom(session, player, currentRoundMatches, current, random);
    }

    private void pruneDisconnectedTeams(EventSession session) {
        MicetPvP plugin = session.getManager().getPlugin();
        PartyHandler partyHandler = plugin == null ? null : plugin.getPartyHandler();
        Iterator<EventTeam> it = activeTeams.iterator();
        while (it.hasNext()) {
            EventTeam team = it.next();
            boolean invalid = !team.hasAnyOnlineMember();
            if (!invalid && session.getScope() == EventScope.PUBLIC
                    && session.getOptions().getTeamSize() >= 2
                    && team.getSourcePartyId() != null
                    && partyHandler != null) {
                Party existing = null;
                for (Party p : partyHandler.getParties()) {
                    if (team.getSourcePartyId().equals(p.getPartyId())) {
                        existing = p;
                        break;
                    }
                }
                if (existing == null || existing.getMembers().size() != session.getOptions().getTeamSize()) {
                    invalid = true;
                }
            }
            if (invalid) {
                it.remove();
                if (!eliminatedTeams.contains(team)) {
                    eliminatedTeams.add(team);
                }
                for (UUID member : team.getMembers()) {
                    session.unregisterPlayerInternal(member);
                }
            }
        }
    }

    private boolean isTeamReady(EventTeam team) {
        for (UUID member : team.getMembers()) {
            Player player = Bukkit.getPlayer(member);
            if (player == null || !player.isOnline()) {
                return false;
            }
        }
        return !team.isEmpty();
    }

    private boolean isTeamInLiveMatch(EventTeam team) {
        for (MatchPairing pairing : matchPairings.values()) {
            if (pairing.getFirst() == team || pairing.getSecond() == team) {
                return true;
            }
        }
        return false;
    }

    private void broadcastRecruitInvite(EventSession session) {
        KitType kit = session.getOptions().resolveKitType();
        String kitName = kit != null ? kit.getDisplayName() : String.valueOf(session.getOptions().getKitId());
        EventNotifier.broadcastPublicTournamentInvite(
                session,
                kitName,
                session.getOptions().getTeamSize(),
                activeTeams.size(),
                session.getOptions().getRequiredTeams());
    }

    private static boolean shouldAnnounceCountdown(int seconds) {
        return seconds == 30 || seconds == 15 || seconds == 10 || (seconds >= 1 && seconds <= 5);
    }

    @Override
    public void onEnd(EventSession session) {
        stage = Stage.FINISHED;
        activeTeams.clear();
        pendingPairings.clear();
        currentRoundMatches.clear();
        matchPairings.clear();
        prePairedPartyTeams.clear();
        partyDuoInvites.clear();
    }

    // -------------------------------------------------------------------------
    // Queries for NPC Hologram, Tablist, Commands & Menus
    // -------------------------------------------------------------------------

    public Stage getStage() {
        return stage;
    }

    public int getCurrentRound() {
        return currentRound;
    }

    public int getCountdownSeconds() {
        return countdownSeconds;
    }

    public long getRoundStartedAt() {
        return roundStartedAt;
    }

    public boolean isInInitialCountdown() {
        return stage == Stage.COUNTDOWN && currentRound == 0;
    }

    public boolean isCancelling() {
        return stage == Stage.CANCELLING;
    }

    public List<EventTeam> getActiveTeams() {
        return Collections.unmodifiableList(activeTeams);
    }

    public int getActiveTeamCount() {
        return activeTeams.size();
    }

    public List<Match> getLiveMatches() {
        return TournamentSpectatorController.filterLiveMatches(currentRoundMatches);
    }

    public boolean containsMember(UUID uuid) {
        return findActiveTeam(uuid) != null;
    }

    public boolean containsParty(Party party) {
        return party != null && findTeamByParty(party.getPartyId()) != null;
    }

    private EventTeam findActiveTeam(UUID uuid) {
        for (EventTeam team : activeTeams) {
            if (team.contains(uuid)) {
                return team;
            }
        }
        return null;
    }

    private EventTeam findTeamByParty(UUID partyId) {
        if (partyId == null) {
            return null;
        }
        for (EventTeam team : activeTeams) {
            if (partyId.equals(team.getSourcePartyId())) {
                return team;
            }
        }
        return null;
    }
}
