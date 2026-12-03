package eu.bcz.micetpvp.elo.listener;

import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.elo.EloCalculator;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.elo.repository.EloRepository;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.match.history.MatchHistoryService;
import eu.bcz.micetpvp.postmatchinv.PostMatchInvHandler;
import eu.bcz.micetpvp.postmatchinv.PostMatchInvLang;
import eu.bcz.micetpvp.postmatchinv.listener.PostMatchInvGeneralListener;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.uuid.UUIDCache;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bson.Document;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class EloUpdateListenerTest {

    private PostMatchFixture f;
    private EloHandler eloHandler;
    private EloUpdateListener listener;
    private UUIDCache uuidCache;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
        eloHandler = allocate(EloHandler.class);
        set(eloHandler, "eloData", new ConcurrentHashMap<>());
        set(eloHandler, "eloRepository", mock(EloRepository.class));
        set(f.plugin, "eloHandler", eloHandler);

        uuidCache = new UUIDCache() {
            @Override
            public Map<UUID, String> fetchCache() {
                return Collections.emptyMap();
            }

            @Override
            public void updateCache(UUID uuid, String name) {
            }
        };
        set(f.plugin, "uuidCache", uuidCache);

        listener = new EloUpdateListener(eloHandler, new EloCalculator(35, 7, 25, 7, 25));
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) {
            f.close();
        }
    }

    @Test
    public void soloRankedNotifiesWinnerFinalDeadLoserAndSpectatorImmediatelyOnMatchEnd() throws Exception {
        Player winner = f.player("Alice", 0);
        Player loser = f.player("Bob", 0);
        Player spectator = f.player("Watcher", 0);

        Match match = rankedMatch(0, Collections.singletonList(winner.getUniqueId()),
                Collections.singletonList(loser.getUniqueId()));
        // Reproduces MatchEndEvent timing: final loser has been marked dead and is not yet in spectators.
        set(match.getTeams().get(1), "aliveMembers", new HashSet<UUID>());
        set(match, "spectators", new HashSet<>(Collections.singletonList(spectator.getUniqueId())));

        MatchEndEvent event = new MatchEndEvent(match);
        listener.onMatchEnd(event);
        listener.onMatchEndNotify(event);

        EloCalculator.Result result = match.getEloChange();
        assertNotNull(result);
        assertEquals(result.getWinnerNew(), eloHandler.getElo(winner, f.kit));
        assertEquals(result.getLoserNew(), eloHandler.getElo(loser, f.kit));

        String expected = expectedMessage("Alice", "Bob", result);
        verify(winner, times(1)).sendMessage(expected);
        verify(loser, times(1)).sendMessage(expected);
        verify(spectator, times(1)).sendMessage(expected);
    }

    @Test
    public void teamRankedDeduplicatesDeadSpectatingMembersAndSkipsOfflinePlayers() throws Exception {
        Player a1 = f.player("Alpha1", 0);
        Player a2 = f.player("Alpha2", 0);
        Player b1 = f.player("Beta1", 0);
        Player spectator = f.player("Spec", 0);
        UUID offlineLoser = UUID.randomUUID();
        uuidCache.update(offlineLoser, "BetaOffline");

        Match match = rankedMatch(0, Arrays.asList(a1.getUniqueId(), a2.getUniqueId()),
                Arrays.asList(b1.getUniqueId(), offlineLoser));
        // a2 died earlier and is already spectating; b1 died earlier and already left spectators;
        // offlineLoser disconnected to end the match.
        set(match.getTeams().get(0), "aliveMembers", new HashSet<>(Collections.singletonList(a1.getUniqueId())));
        set(match.getTeams().get(1), "aliveMembers", new HashSet<UUID>());
        set(match, "spectators", new HashSet<>(Arrays.asList(a2.getUniqueId(), spectator.getUniqueId())));

        MatchEndEvent event = new MatchEndEvent(match);
        listener.onMatchEnd(event);
        listener.onMatchEndNotify(event);

        EloCalculator.Result result = match.getEloChange();
        assertNotNull(result);

        String expected = expectedMessage("Alpha1, Alpha2", "Beta1, BetaOffline", result);
        verify(a1, times(1)).sendMessage(expected);
        verify(a2, times(1)).sendMessage(expected);
        verify(b1, times(1)).sendMessage(expected);
        verify(spectator, times(1)).sendMessage(expected);
    }

    @Test
    public void unrankedDrawAndBotMatchesDoNotSettleOrNotify() throws Exception {
        Player winner = f.player("Alice", 0);
        Player loser = f.player("Bob", 0);

        Match unranked = match(f.kit, MatchContext.GENERIC, false, 0,
                Collections.singletonList(winner.getUniqueId()), Collections.singletonList(loser.getUniqueId()));
        set(unranked, "state", MatchState.ENDING);
        set(unranked, "spectators", new HashSet<UUID>());
        dispatchElo(unranked);
        assertNull(unranked.getEloChange());

        Match draw = rankedMatch(-1, Collections.singletonList(winner.getUniqueId()),
                Collections.singletonList(loser.getUniqueId()));
        dispatchElo(draw);
        assertNull(draw.getEloChange());

        Player bot = f.player("BotOpponent", 0);
        BotStoragePolicy.quarantine(bot.getUniqueId());
        Match botMatch = rankedMatch(0, Collections.singletonList(winner.getUniqueId()),
                Collections.singletonList(bot.getUniqueId()));
        dispatchElo(botMatch);
        assertNull(botMatch.getEloChange());

        verify(winner, never()).sendMessage(anyString());
        verify(loser, never()).sendMessage(anyString());
        verify(bot, never()).sendMessage(anyString());
    }

    @Test
    public void eventPrioritiesOrderSettlementBeforeHistoryAndNotificationWithoutTerminateHandler() throws Exception {
        EventHandler settle = EloUpdateListener.class
                .getMethod("onMatchEnd", MatchEndEvent.class)
                .getAnnotation(EventHandler.class);
        EventHandler history = PostMatchInvGeneralListener.class
                .getMethod("onMatchEnd", MatchEndEvent.class)
                .getAnnotation(EventHandler.class);
        EventHandler notify = EloUpdateListener.class
                .getMethod("onMatchEndNotify", MatchEndEvent.class)
                .getAnnotation(EventHandler.class);

        assertEquals(EventPriority.NORMAL, settle.priority());
        assertEquals(EventPriority.HIGHEST, history.priority());
        assertEquals(EventPriority.MONITOR, notify.priority());
        assertTrue(settle.priority().ordinal() < history.priority().ordinal());
        assertTrue(history.priority().ordinal() < notify.priority().ordinal());

        for (Method method : EloUpdateListener.class.getDeclaredMethods()) {
            for (Class<?> parameter : method.getParameterTypes()) {
                assertNotEquals("EloUpdateListener must not announce on MatchTerminateEvent",
                        MatchTerminateEvent.class, parameter);
            }
        }
    }

    @Test
    public void eloChangeMessageArrivesImmediatelyAfterPostMatchInventorySummary() throws Exception {
        Player winner = f.player("Alice", 0);
        Player loser = f.player("Bob", 0);

        MatchHistoryService historyService = allocate(MatchHistoryService.class);
        Map<String, Document> pending = new LinkedHashMap<>();
        set(historyService, "lock", new Object());
        set(historyService, "cache", new LinkedHashMap<String, Document>());
        set(historyService, "pending", pending);
        set(historyService, "memoryOnly", new LinkedHashMap<String, Document>());
        set(historyService, "latestViewed", new HashMap<UUID, UUID>());
        set(historyService, "flushQueued", new AtomicBoolean());
        set(historyService, "closing", true);
        set(f.plugin, "matchHistoryService", historyService);
        PostMatchInvHandler postMatchInvHandler = allocate(PostMatchInvHandler.class);
        set(f.plugin, "postMatchInvHandler", postMatchInvHandler);
        PostMatchInvLang.reload();

        Match match = rankedMatch(0, Collections.singletonList(winner.getUniqueId()),
                Collections.singletonList(loser.getUniqueId()));
        long now = System.currentTimeMillis();
        set(match, "startedAt", new Date(now - 10_000L));
        set(match, "endedAt", new Date(now));
        set(match.getTeams().get(1), "aliveMembers", new HashSet<UUID>());
        set(match, "spectators", new HashSet<UUID>());

        PostMatchInvGeneralListener postMatchListener = new PostMatchInvGeneralListener();
        MatchEndEvent event = new MatchEndEvent(match);

        // Execute in Bukkit EventPriority order: NORMAL -> HIGHEST -> MONITOR
        listener.onMatchEnd(event);
        assertNotNull(match.getEloChange());
        postMatchListener.onMatchEnd(event);
        listener.onMatchEndNotify(event);

        Document recorded = pending.get(match.getHistoryId().toString());
        assertNotNull(recorded);
        Document payload = Document.parse(recorded.getString("payload"));
        assertNotNull(payload.get("eloChange", Document.class));

        String expectedElo = expectedMessage("Alice", "Bob", match.getEloChange());
        String line = ChatColor.DARK_GRAY.toString() + ChatColor.STRIKETHROUGH
                + "-----------------------------------------";

        InOrder winnerOrder = inOrder(winner);
        winnerOrder.verify(winner, times(2)).sendMessage(line);
        winnerOrder.verify(winner, times(1)).sendMessage(expectedElo);

        InOrder loserOrder = inOrder(loser);
        loserOrder.verify(loser, times(2)).sendMessage(line);
        loserOrder.verify(loser, times(1)).sendMessage(expectedElo);
    }

    private Match rankedMatch(int winnerIndex, List<UUID> teamA, List<UUID> teamB) throws Exception {
        Match match = match(f.kit, MatchContext.GENERIC, true, winnerIndex, teamA, teamB);
        set(match, "state", MatchState.ENDING);
        set(match, "spectators", new HashSet<UUID>());
        return match;
    }

    private void dispatchElo(Match match) {
        MatchEndEvent event = new MatchEndEvent(match);
        listener.onMatchEnd(event);
        listener.onMatchEndNotify(event);
    }

    private String expectedMessage(String winnerNames, String loserNames, EloCalculator.Result result) {
        return ChatColor.translateAlternateColorCodes('&',
                String.format("&bElo Changes: &a%s +%d (%d) &c%s -%d (%d)",
                        winnerNames, result.getWinnerGain(), result.getWinnerNew(),
                        loserNames, -result.getLoserGain(), result.getLoserNew()));
    }
}
