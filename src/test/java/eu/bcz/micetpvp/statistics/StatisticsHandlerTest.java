package eu.bcz.micetpvp.statistics;

import com.mongodb.client.*;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bson.Document;
import org.bukkit.entity.Player;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.junit.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Predicate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;

public class StatisticsHandlerTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), bot = UUID.randomUUID();
    private final Set<UUID> bots = new HashSet<>();
    private final Map<UUID, Document> documents = new HashMap<>();
    private final Map<UUID, Match> playing = new HashMap<>();
    private final List<RuntimeException> errors = new ArrayList<>();
    private KitType kit;
    private Object previousPlugin;
    private Field instance;
    private int reads, writes;

    @Before public void setup() throws Exception {
        instance = MicetPvP.class.getDeclaredField("instance"); instance.setAccessible(true);
        previousPlugin = instance.get(null);
        MicetPvP plugin = allocate(MicetPvP.class);
        MatchHandler handler = allocate(MatchHandler.class);
        set(handler, "playingMatchCache", playing); set(handler, "spectatingMatchCache", new HashMap<>());
        set(plugin, "matchHandler", handler); instance.set(null, plugin);
        kit = kit(); bots.add(bot);
    }
    @After public void cleanup() throws Exception { instance.set(null, previousPlugin); }

    @Test public void botJoinQuitAndPeriodicSaveNeverLoadOrCreateStatistics() {
        StatisticsHandler stats = handler(bots::contains);
        Player botPlayer = player(bot, null);
        stats.onJoin(new PlayerJoinEvent(botPlayer, null));
        stats.onQuit(new PlayerQuitEvent(botPlayer, null));
        stats.flush();
        assertEquals(0, reads);
        assertEquals(0, writes);
        assertTrue(documents.isEmpty());
    }

    @Test public void botMatchCannotChangeExistingHumanWinsLossesKillsOrDeaths() throws Exception {
        Document original = new Document("_id", a.toString()).append("GLOBAL", baseline());
        documents.put(a, original);
        StatisticsHandler stats = handler(bots::contains);
        stats.loadStatistics(a);
        Match match = MatchFixtures.match(kit, new MatchContext(MatchKind.BOT_DUEL), false,
                0, team(a), team(bot));
        playing.put(a, match);
        stats.onDeath(new PlayerDeathEvent(player(a, player(bot, null)), Collections.emptyList(), 0, null));
        stats.onMatchEnd(new MatchTerminateEvent(match));
        stats.flush();
        assertEquals(5D, number(a, "WINS"), 0D);
        assertEquals(2D, number(a, "LOSSES"), 0D);
        assertEquals(3D, number(a, "KILLS"), 0D);
        assertEquals(1D, number(a, "DEATHS"), 0D);
        assertFalse(documents.containsKey(bot));
    }

    @Test public void registeredBotInGenericPartyMatchExcludesStatisticsForEveryHuman() throws Exception {
        StatisticsHandler stats = handler(bots::contains);
        stats.loadStatistics(a); stats.loadStatistics(b);
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, 0, team(a), team(b, bot));
        playing.put(b, match);
        stats.onDeath(new PlayerDeathEvent(player(b, player(a, null)), Collections.emptyList(), 0, null));
        stats.onMatchEnd(new MatchTerminateEvent(match));
        stats.flush();
        assertEquals(0D, number(a, "WINS"), 0D);
        assertEquals(0D, number(a, "KILLS"), 0D);
        assertEquals(0D, number(b, "LOSSES"), 0D);
        assertEquals(0D, number(b, "DEATHS"), 0D);
    }

    @Test public void realPlayersWithBotShapedNamesStillAccumulateNormalStatistics() throws Exception {
        StatisticsHandler stats = handler(bots::contains);
        stats.loadStatistics(a); stats.loadStatistics(b);
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, 0, team(a), team(b));
        playing.put(b, match);
        stats.onDeath(new PlayerDeathEvent(player(b, player(a, null)), Collections.emptyList(), 0, null));
        stats.onMatchEnd(new MatchTerminateEvent(match));
        stats.flush();
        assertEquals("_ABC123", documents.get(a).getString("lastUsername"));
        assertEquals(1D, number(a, "WINS"), 0D);
        assertEquals(1D, number(a, "KILLS"), 0D);
        assertEquals(1D, number(b, "LOSSES"), 0D);
        assertEquals(1D, number(b, "DEATHS"), 0D);
    }

    @Test public void playerConfirmedAsBotAfterLoadingIsNotPersistedOnQuitOrFlush() {
        StatisticsHandler stats = handler(bots::contains);
        stats.loadStatistics(a);
        bots.add(a);
        stats.onQuit(new PlayerQuitEvent(player(a, null), null));
        stats.flush();
        assertEquals(0, writes);
        assertFalse(documents.containsKey(a));
    }

    @Test public void failedIdentityLookupDoesNotReadOrCreateHumanStatistics() {
        StatisticsHandler stats = handler(uuid -> { throw new IllegalStateException("registry unavailable"); });
        try { stats.loadStatistics(a); fail("Lookup failure must propagate to the worker's error handler"); }
        catch (IllegalStateException expected) { }
        assertEquals(0, reads); assertEquals(0, writes);
    }

    private StatisticsHandler handler(Predicate<UUID> identities) {
        @SuppressWarnings("unchecked") MongoCollection<Document> collection = (MongoCollection<Document>) Proxy.newProxyInstance(
                MongoCollection.class.getClassLoader(), new Class<?>[]{MongoCollection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("find")) {
                        reads++;
                        UUID uuid = UUID.fromString(((Document) args[0]).getString("_id"));
                        return Proxy.newProxyInstance(FindIterable.class.getClassLoader(), new Class<?>[]{FindIterable.class},
                                (p, m, values) -> m.getName().equals("first") && documents.containsKey(uuid)
                                        ? new Document(documents.get(uuid)) : null);
                    }
                    if (method.getName().equals("updateOne")) {
                        writes++;
                        UUID uuid = UUID.fromString(((Document) args[0]).getString("_id"));
                        Document update = ((Document) args[1]).get("$set", Document.class);
                        documents.put(uuid, new Document(update).append("_id", uuid.toString()));
                    }
                    return null;
                });
        return new StatisticsHandler(collection, identities, Runnable::run, uuid -> "_ABC123",
                () -> Collections.singletonList(kit), errors::add);
    }
    private Player player(UUID uuid, Player killer) {
        try {
            TestPlayer player = allocate(TestPlayer.class);
            player.uuid = uuid; player.killer = killer;
            return player;
        } catch (Exception error) { throw new AssertionError(error); }
    }
    public static class TestPlayer extends CraftPlayer {
        UUID uuid; Player killer;
        public TestPlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return uuid; }
        @Override public Player getKiller() { return killer; }
        @Override public String getName() { return "_ABC123"; }
    }
    private List<UUID> team(UUID... players) { return Arrays.asList(players); }
    private Document baseline() {
        return new Document("WINS", 5D).append("LOSSES", 2D).append("KILLS", 3D).append("DEATHS", 1D);
    }
    private double number(UUID uuid, String name) {
        Number value = documents.get(uuid).get("GLOBAL", Document.class).get(name, Number.class);
        return value == null ? 0D : value.doubleValue();
    }
}
