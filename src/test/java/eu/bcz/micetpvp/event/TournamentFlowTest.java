package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.mode.TournamentPairingStrategy;
import eu.bcz.micetpvp.event.mode.TournamentPairingStrategy.PairResult;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.match.wins.MatchWinService;
import eu.bcz.micetpvp.postmatchinv.PostMatchInvHandler;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Matchers.*;
import static org.mockito.Mockito.*;

public class TournamentFlowTest {

    private PostMatchFixture f;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
        eu.revils.revilspvp.kt.uuid.UUIDCache uuidCache = new eu.revils.revilspvp.kt.uuid.UUIDCache() {
            @Override public Map<UUID, String> fetchCache() { return Collections.emptyMap(); }
            @Override public void updateCache(UUID uuid, String name) { }
        };
        set(f.plugin, "uuidCache", uuidCache);
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) f.close();
    }

    @Test
    public void pairingStrategyShufflesAndPreventsConsecutiveByes() {
        EventTeam a = new EventTeam(UUID.randomUUID());
        EventTeam b = new EventTeam(UUID.randomUUID());
        EventTeam c = new EventTeam(UUID.randomUUID());
        List<EventTeam> teams = Arrays.asList(a, b, c);
        Random random = new Random(42L);

        EventTeam previousBye = null;
        for (int round = 1; round <= 12; round++) {
            PairResult result = TournamentPairingStrategy.pairRound(teams, round, random);
            assertEquals(1, result.getPairings().size());
            assertNotNull(result.getByeTeam());
            if (previousBye != null) {
                assertNotSame("Team must not receive consecutive byes across round " + round,
                        previousBye, result.getByeTeam());
            }
            previousBye = result.getByeTeam();
        }
        // Over 12 rounds among 3 teams, every team should receive exactly 4 byes.
        assertEquals(4, a.getByeCount());
        assertEquals(4, b.getByeCount());
        assertEquals(4, c.getByeCount());
    }

    @Test
    public void byeTeamAutoSpectatesLiveMatchAndOptionBCancelLetsRoundFinish() throws Exception {
        Player p1 = f.player("Alice", 0);
        Player p2 = f.player("Bob", 0);
        Player p3 = f.player("Carol", 0);
        Player admin = f.player("Admin", 0);
        when(admin.hasPermission(EventType.ADMIN_PERMISSION)).thenReturn(true);

        org.bukkit.World world = mock(org.bukkit.World.class);
        when(world.getSpawnLocation()).thenReturn(new org.bukkit.Location(world, 0, 65, 0));
        set(org.bukkit.Bukkit.getServer(), "worlds", Collections.singletonMap("world", world));
        eu.bcz.micetpvp.arena.Arena arena = allocate(eu.bcz.micetpvp.arena.Arena.class);
        set(arena, "spectatorSpawn", new org.bukkit.Location(world, 0, 70, 0));
        set(arena, "team1Spawn", new org.bukkit.Location(world, 0, 65, 0));
        set(arena, "team2Spawn", new org.bukkit.Location(world, 10, 65, 0));

        List<Match> startedMatches = new ArrayList<>();
        EventOptions opts = EventOptions.builder().kit(f.kit).teamSize(1).requiredTeams(3).build();
        EventSession session = f.events.hostPublic(admin, EventType.TOURNAMENT, opts);
        assertNotNull(session);
        TournamentMode mode = (TournamentMode) session.getMode();
        mode.setMatchLauncher((teams, kit, ctx) -> {
            assertEquals(MatchKind.TOURNAMENT, ctx.getKind());
            assertNotNull(ctx.getTournamentSessionId());
            try {
                Match m = match(kit, ctx, false, -1,
                        new ArrayList<>(teams.get(0).getAllMembers()),
                        new ArrayList<>(teams.get(1).getAllMembers()));
                set(m, "state", MatchState.IN_PROGRESS);
                set(m, "arena", arena);
                set(m, "spectators", new HashSet<UUID>());
                set(m, "spectatorMessagesUsed", new HashSet<UUID>());
                set(m, "returnedToLobbyEarly", new HashSet<UUID>());
                set(m, "allPlayers", new HashSet<UUID>());
                startedMatches.add(m);
                return m;
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        assertTrue(f.events.joinPublic(p1, session));
        assertTrue(f.events.joinPublic(p2, session));
        assertTrue(f.events.joinPublic(p3, session));
        // 1v1 solo players were NOT forced into creating Parties!
        assertNull(f.plugin.getPartyHandler().getParty(p1));
        assertEquals(TournamentMode.Stage.COUNTDOWN, mode.getStage());

        // Fast-forward countdown to start Round 1 synchronously.
        int guard = 0;
        while (mode.getStage() == TournamentMode.Stage.COUNTDOWN && guard++ < 40) {
            mode.onTick(session);
        }
        assertEquals(TournamentMode.Stage.IN_PROGRESS, mode.getStage());
        assertEquals(1, mode.getCurrentRound());
        assertEquals(1, startedMatches.size());

        // Verify the odd bye player was automatically added as a spectator of the live match!
        Match liveMatch = startedMatches.get(0);
        assertEquals("Bye player must be auto-attached as spectator of live match",
                1, liveMatch.getSpectators().size());

        // Execute Option-B cancel while match is running: stays in CANCELLING until match ends.
        assertTrue(f.events.cancel(admin, session));
        assertEquals(EventState.CANCELLING, session.getState());
        assertEquals(TournamentMode.Stage.CANCELLING, mode.getStage());
        assertNotNull(f.events.getActivePublicTournament());

        // Match naturally terminates -> tournament ends cleanly without starting Round 2.
        set(liveMatch, "state", MatchState.TERMINATED);
        set(liveMatch, "winner", liveMatch.getTeams().get(0));
        mode.onMatchTerminate(session, new MatchTerminateEvent(liveMatch));

        assertEquals(EventState.ENDED, session.getState());
        assertNull(f.events.getActivePublicTournament());
        assertEquals(1, startedMatches.size()); // No Round 2 match launched!
    }

    @Test
    public void tournamentMatchesAreExcludedFromWinsAndHistory() throws Exception {
        Player p1 = f.player("Winner", 0);
        Player p2 = f.player("Loser", 0);
        MatchContext tournamentContext = new MatchContext(MatchKind.TOURNAMENT)
                .withTournamentSessionId(UUID.randomUUID());
        Match match = match(f.kit, tournamentContext, false, -1,
                Collections.singletonList(p1.getUniqueId()),
                Collections.singletonList(p2.getUniqueId()));
        set(match, "winner", match.getTeams().get(0));

        AtomicInteger recordedWins = new AtomicInteger();
        Constructor<MatchWinService> ctor = MatchWinService.class.getDeclaredConstructor(
                java.util.concurrent.Executor.class, Predicate.class, BiConsumer.class);
        ctor.setAccessible(true);
        MatchWinService winService = ctor.newInstance(
                (java.util.concurrent.Executor) Runnable::run,
                (Predicate<UUID>) u -> false,
                (BiConsumer<UUID, Boolean>) (u, q) -> recordedWins.incrementAndGet());

        winService.onMatchEnd(new MatchEndEvent(match));
        assertEquals("Tournament match must NOT increment normal wins", 0, recordedWins.get());

        // PostMatchInvHandler skips tournament matches cleanly without touching MatchHistoryService (null in fixture).
        PostMatchInvHandler postMatch = allocate(PostMatchInvHandler.class);
        postMatch.recordMatch(match); // Would NPE on null MatchHistoryService if not excluded!
    }
}
