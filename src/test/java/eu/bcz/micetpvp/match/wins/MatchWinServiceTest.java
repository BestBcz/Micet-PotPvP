package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import org.junit.Test;
import sun.misc.Unsafe;
import java.lang.reflect.Field;
import java.util.*;
import static org.junit.Assert.*;

public class MatchWinServiceTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), bot = UUID.randomUUID();

    @Test public void repeatedEndEventCountsOnceAndUsesSnapshotWhenMatchChangesBeforeWorkerRuns() throws Exception {
        List<Runnable> jobs = new ArrayList<>();
        Map<UUID, Long> totals = new HashMap<>(), qualifying = new HashMap<>();
        MatchWinService service = service(jobs, totals, qualifying, Collections.emptySet());
        Match match = match(false, 0, MatchContext.GENERIC, team(a), team(b));
        service.onMatchEnd(new MatchEndEvent(match));
        service.onMatchEnd(new MatchEndEvent(match));
        assertEquals(1, jobs.size());
        set(match, "ranked", true);
        set(match, "winner", match.getTeams().get(1));
        jobs.get(0).run();
        assertEquals(Collections.singletonMap(a, 1L), totals);
        assertEquals(Collections.singletonMap(a, 1L), qualifying);
    }

    @Test public void rankedTeamAndFfaWinsCountTotalsButNotQualification() throws Exception {
        List<Runnable> jobs = new ArrayList<>();
        Map<UUID, Long> totals = new HashMap<>(), qualifying = new HashMap<>();
        MatchWinService service = service(jobs, totals, qualifying, Collections.emptySet());
        service.onMatchEnd(new MatchEndEvent(match(true, 0, MatchContext.GENERIC, team(a), team(b))));
        service.onMatchEnd(new MatchEndEvent(match(false, 0, MatchContext.GENERIC, team(a, c), team(b))));
        service.onMatchEnd(new MatchEndEvent(match(false, 2, new MatchContext(MatchKind.PARTY_FFA), team(a), team(b), team(c))));
        for (Runnable job : jobs) job.run();
        assertEquals(Long.valueOf(2), totals.get(a));
        assertEquals(Long.valueOf(2), totals.get(c));
        assertTrue(qualifying.isEmpty());
    }

    @Test public void botContextStillExcludesMatchAfterBotCleanupAndBeforeAnyRegistryCall() throws Exception {
        List<Runnable> jobs = new ArrayList<>();
        Map<UUID, Long> totals = new HashMap<>();
        MatchWinService service = new MatchWinService(jobs::add,
                uuid -> { throw new AssertionError("Context already proves this is a bot match"); },
                (uuid, eligible) -> totals.merge(uuid, 1L, Long::sum));
        MatchContext context = new MatchContext(MatchKind.BOT_DUEL);
        service.onMatchEnd(new MatchEndEvent(match(false, 0, context, team(a), team(bot))));
        jobs.get(0).run();
        assertTrue(totals.isEmpty());
    }

    @Test public void registeredBotInAnyTeamExcludesEntireMatchEvenIfBotIsNotWinner() throws Exception {
        List<Runnable> jobs = new ArrayList<>();
        Map<UUID, Long> totals = new HashMap<>(), qualifying = new HashMap<>();
        MatchWinService service = service(jobs, totals, qualifying, Collections.singleton(bot));
        service.onMatchEnd(new MatchEndEvent(match(false, 0, MatchContext.GENERIC, team(a, c), team(b, bot))));
        jobs.get(0).run();
        assertTrue(totals.isEmpty());
        assertTrue(qualifying.isEmpty());
    }

    @Test public void drawDoesNotQueueAnyCounterWrites() throws Exception {
        List<Runnable> jobs = new ArrayList<>();
        MatchWinService service = service(jobs, new HashMap<>(), new HashMap<>(), Collections.emptySet());
        service.onMatchEnd(new MatchEndEvent(match(false, -1, MatchContext.GENERIC, team(a), team(b))));
        assertTrue(jobs.isEmpty());
    }

    @Test public void failedIdentityLookupCannotCommitAnyWinners() throws Exception {
        Map<UUID, Long> totals = new HashMap<>();
        MatchWinService service = new MatchWinService(Runnable::run,
                uuid -> { throw new IllegalStateException("registry offline"); },
                (uuid, eligible) -> totals.merge(uuid, 1L, Long::sum));
        try {
            service.onMatchEnd(new MatchEndEvent(match(false, 0, MatchContext.GENERIC, team(a), team(b))));
            fail("Must not count an unverified match");
        } catch (IllegalStateException expected) { }
        assertTrue(totals.isEmpty());
    }

    @Test public void initializationGateRejectsMatchesBeforeAllocatingAnArena() throws Exception {
        Field instance = eu.bcz.micetpvp.MicetPvP.class.getDeclaredField("instance"); instance.setAccessible(true);
        Field server = org.bukkit.Bukkit.class.getDeclaredField("server"); server.setAccessible(true);
        Object previousPlugin = instance.get(null), previousServer = server.get(null);
        try {
            eu.bcz.micetpvp.MicetPvP plugin = eu.bcz.micetpvp.testutil.MatchFixtures.allocate(eu.bcz.micetpvp.MicetPvP.class);
            org.bukkit.craftbukkit.v1_7_R4.CraftServer fakeServer = eu.bcz.micetpvp.testutil.MatchFixtures.allocate(
                    org.bukkit.craftbukkit.v1_7_R4.CraftServer.class);
            net.minecraft.server.v1_7_R4.DedicatedPlayerList players = eu.bcz.micetpvp.testutil.MatchFixtures.allocate(
                    net.minecraft.server.v1_7_R4.DedicatedPlayerList.class);
            Field uuidMap = net.minecraft.server.v1_7_R4.PlayerList.class.getDeclaredField("uuidMap");
            uuidMap.setAccessible(true); uuidMap.set(players, new HashMap<>());
            set(fakeServer, "playerList", players);
            server.set(null, fakeServer);
            MatchWinService service = new MatchWinService(Runnable::run, uuid -> false, (uuid, eligible) -> { });
            set(service, "ready", false); set(plugin, "matchWinService", service); instance.set(null, plugin);
            MatchHandler handler = eu.bcz.micetpvp.testutil.MatchFixtures.allocate(MatchHandler.class);
            assertNull(handler.startMatch(Arrays.asList(new MatchTeam(a), new MatchTeam(b)), null,
                    false, false, MatchContext.GENERIC));
        } finally { instance.set(null, previousPlugin); server.set(null, previousServer); }
    }

    @Test public void shutdownDrainsQueuedWritesAndRejectsNewWork() throws Exception {
        java.util.concurrent.atomic.AtomicInteger writes = new java.util.concurrent.atomic.AtomicInteger();
        MatchWinService service = new MatchWinService(eu.bcz.micetpvp.testutil.MatchFixtures.allocate(
                eu.bcz.micetpvp.MicetPvP.class));
        service.submit("Queued save", writes::incrementAndGet);
        service.shutdown();
        service.submit("Late save", writes::incrementAndGet);
        assertEquals(1, writes.get());
    }

    private MatchWinService service(List<Runnable> jobs, Map<UUID, Long> totals, Map<UUID, Long> qualifying, Set<UUID> bots) {
        return new MatchWinService(jobs::add, bots::contains, (uuid, eligible) -> {
            totals.merge(uuid, 1L, Long::sum);
            if (eligible) qualifying.merge(uuid, 1L, Long::sum);
        });
    }
    private List<UUID> team(UUID... players) { return Arrays.asList(players); }
    @SafeVarargs private final Match match(boolean ranked, int winner, MatchContext context, List<UUID>... members) throws Exception {
        Field unsafe = Unsafe.class.getDeclaredField("theUnsafe"); unsafe.setAccessible(true);
        Match match = (Match) ((Unsafe) unsafe.get(null)).allocateInstance(Match.class);
        List<MatchTeam> teams = new ArrayList<>();
        for (List<UUID> team : members) teams.add(new MatchTeam(team));
        set(match, "teams", teams); set(match, "winner", winner < 0 ? null : teams.get(winner));
        set(match, "ranked", ranked); set(match, "context", context); set(match, "historyId", UUID.randomUUID());
        return match;
    }
    private void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }
}
