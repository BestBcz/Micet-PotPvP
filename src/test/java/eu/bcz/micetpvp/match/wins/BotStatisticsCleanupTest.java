package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import org.junit.Test;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.Assert.*;

public class BotStatisticsCleanupTest {
    private final UUID human = UUID.randomUUID(), bot = UUID.randomUUID(), redisOnly = UUID.randomUUID();

    @Test public void cleansLateConfirmedBotsWithoutResettingHumanWinsOrQualification() {
        MemoryStore store = populatedStore();
        MatchWinMigrationTest.MemoryQualifications qualification = qualifications();
        Map<UUID, Integer> queries = new HashMap<>();
        BotStatisticsCleanup.Report report = new BotStatisticsCleanup().run(store, qualification, uuid -> {
            queries.merge(uuid, 1, Integer::sum);
            return !uuid.equals(human);
        });
        assertEquals(3, report.checkedPlayers);
        assertEquals(2, report.botPlayers);
        assertEquals(1, report.removedMatches);
        assertEquals(1, report.removedStatistics);
        assertEquals(Long.valueOf(42), store.rows.get(BotStatisticsCleanup.Source.MATCHES).get(human).getLong("wins"));
        assertEquals("_ABC123", store.rows.get(BotStatisticsCleanup.Source.STATISTICS).get(human).getString("lastUsername"));
        assertEquals(Collections.singletonMap(human, 19L), qualification.counts);
        assertEquals(2, store.backups.size());
        assertEquals(Long.valueOf(500), store.backups.get(0).getLong("wins"));
        assertEquals("BOT_BUILDUHCFR5", store.backups.get(1).getString("lastUsername"));
        assertEquals(2, store.closed);
        for (Integer count : queries.values()) assertEquals(Integer.valueOf(1), count);
    }

    @Test public void nameCandidatesAloneNeverAuthorizeDeletingHumanDocuments() {
        MemoryStore store = populatedStore();
        MatchWinMigrationTest.MemoryQualifications qualification = qualifications();
        BotStatisticsCleanup.Report report = new BotStatisticsCleanup().run(store, qualification, uuid -> false);
        assertEquals(0, report.botPlayers);
        assertEquals(2, store.rows.get(BotStatisticsCleanup.Source.MATCHES).size());
        assertEquals(2, store.rows.get(BotStatisticsCleanup.Source.STATISTICS).size());
        assertTrue(store.backups.isEmpty());
        assertEquals(3, qualification.counts.size());
    }

    @Test public void registryFailureStopsBeforeAnyDeletionAndClosesScans() {
        MemoryStore store = populatedStore();
        MatchWinMigrationTest.MemoryQualifications qualification = qualifications();
        try {
            new BotStatisticsCleanup().run(store, qualification, uuid -> {
                if (uuid.equals(redisOnly)) throw new IllegalStateException("registry unavailable");
                return uuid.equals(bot);
            });
            fail("Failed identity lookup must abort cleanup");
        } catch (IllegalStateException expected) { }
        assertTrue(store.backups.isEmpty());
        assertEquals(2, store.rows.get(BotStatisticsCleanup.Source.MATCHES).size());
        assertEquals(3, qualification.counts.size());
        assertEquals(2, store.closed);
    }

    @Test public void interruptedCleanupResumesWithoutTouchingHumanCountersOrDuplicatingBackups() {
        MemoryStore store = populatedStore();
        MatchWinMigrationTest.MemoryQualifications qualification = qualifications();
        qualification.failDeleteOnce = bot;
        try {
            new BotStatisticsCleanup().run(store, qualification, bot::equals);
            fail("Redis failure must be reported");
        } catch (IllegalStateException expected) { }
        assertFalse(store.rows.get(BotStatisticsCleanup.Source.MATCHES).containsKey(bot));
        assertFalse(store.rows.get(BotStatisticsCleanup.Source.STATISTICS).containsKey(bot));
        assertTrue(qualification.counts.containsKey(bot));
        new BotStatisticsCleanup().run(store, qualification, bot::equals);
        assertFalse(qualification.counts.containsKey(bot));
        assertEquals(2, store.backups.size());
        assertEquals(Long.valueOf(42), store.rows.get(BotStatisticsCleanup.Source.MATCHES).get(human).getLong("wins"));
        assertEquals(Long.valueOf(19), qualification.counts.get(human));
    }

    @Test public void newlyRegisteredIdentityIsFoundOnNextRunAndMalformedIdsAreRetained() {
        MemoryStore store = populatedStore();
        store.extra = new Document("_id", "invalid");
        MatchWinMigrationTest.MemoryQualifications qualification = qualifications();
        new BotStatisticsCleanup().run(store, qualification, uuid -> false);
        BotStatisticsCleanup.Report report = new BotStatisticsCleanup().run(store, qualification, bot::equals);
        assertEquals(2, report.invalidIds);
        assertEquals("invalid", store.extra.getString("_id"));
        assertEquals(1, report.removedMatches);
        assertEquals(1, report.removedStatistics);
    }

    private MemoryStore populatedStore() {
        MemoryStore store = new MemoryStore();
        store.rows.get(BotStatisticsCleanup.Source.MATCHES).put(human, new Document("_id", human.toString()).append("wins", 42L));
        store.rows.get(BotStatisticsCleanup.Source.MATCHES).put(bot, new Document("_id", bot.toString()).append("wins", 500L));
        store.rows.get(BotStatisticsCleanup.Source.STATISTICS).put(human,
                new Document("_id", human.toString()).append("lastUsername", "_ABC123").append("GLOBAL", new Document("WINS", 20D)));
        store.rows.get(BotStatisticsCleanup.Source.STATISTICS).put(bot,
                new Document("_id", bot.toString()).append("lastUsername", "BOT_BUILDUHCFR5").append("GLOBAL", new Document("WINS", 500D)));
        return store;
    }

    private MatchWinMigrationTest.MemoryQualifications qualifications() {
        MatchWinMigrationTest.MemoryQualifications qualification = new MatchWinMigrationTest.MemoryQualifications();
        qualification.counts.put(human, 19L);
        qualification.counts.put(bot, 100L);
        qualification.counts.put(redisOnly, 50L);
        return qualification;
    }

    private static final class MemoryStore implements BotStatisticsCleanup.Store {
        final Map<BotStatisticsCleanup.Source, Map<UUID, Document>> rows = new EnumMap<>(BotStatisticsCleanup.Source.class);
        final List<Document> backups = new ArrayList<>();
        int closed;
        Document extra;
        MemoryStore() { for (BotStatisticsCleanup.Source source : BotStatisticsCleanup.Source.values()) rows.put(source, new LinkedHashMap<>()); }
        @Override public Stream<Document> rows(BotStatisticsCleanup.Source source) {
            Stream<Document> result = rows.get(source).values().stream();
            if (extra != null) result = Stream.concat(result, Stream.of(extra));
            return result.onClose(() -> closed++);
        }
        @Override public boolean backupAndDelete(BotStatisticsCleanup.Source source, UUID uuid) {
            Document original = rows.get(source).get(uuid);
            if (original == null) return false;
            backups.add(original);
            rows.get(source).remove(uuid);
            return true;
        }
    }
}
