package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import org.junit.Test;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.Assert.*;

public class MatchWinMigrationTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
    private final UUID bot = UUID.randomUUID(), oldPlayer = UUID.randomUUID();

    @Test public void rebuildsDifferentTotalsAndQualificationAndRemovesOnlyConfirmedBots() {
        MemoryStore store = new MemoryStore();
        store.legacy.add(match(false, 0, team(a), team(b)));
        store.legacy.add(match(true, 0, team(a), team(b)));
        store.legacy.add(match(false, 0, team(a, c), team(b, d)));
        store.legacy.add(match(false, 2, team(a), team(b), team(c)));
        store.legacy.add(match(false, 0, team(a), team(bot)));
        store.legacy.add(match(false, -1, team(a), team(b)));
        store.legacy.add(new Document("winner", 200));
        Document humanStats = new Document("_id", a.toString()).append("lastUsername", "_ABC123")
                .append("GLOBAL", new Document("WINS", 333D));
        store.statistics.put(a, humanStats);
        store.statistics.put(bot, new Document("_id", bot.toString()).append("lastUsername", "ordinary_name"));
        MemoryQualifications qualifications = new MemoryQualifications();
        qualifications.counts.put(a, 999L);
        qualifications.counts.put(bot, 50L);
        qualifications.counts.put(oldPlayer, 12L);
        Map<UUID, Integer> calls = new HashMap<>();

        MatchWinMigration.Report report = new MatchWinMigration().run(store, qualifications, uuid -> {
            calls.merge(uuid, 1, Integer::sum); return uuid.equals(bot);
        });

        assertEquals(Long.valueOf(3), store.wins.get(a));
        assertEquals(Long.valueOf(2), store.wins.get(c));
        assertEquals(2, store.wins.size());
        assertEquals(Long.valueOf(1), qualifications.counts.get(a));
        assertEquals(Long.valueOf(0), qualifications.counts.get(c));
        assertEquals(Long.valueOf(0), qualifications.counts.get(oldPlayer));
        assertFalse(qualifications.counts.containsKey(bot));
        assertSame(humanStats, store.statistics.get(a));
        assertFalse(store.statistics.containsKey(bot));
        assertEquals(7, store.legacy.size()); // Archives are retained, including malformed data.
        assertEquals(1, report.botMatches);
        assertEquals(1, report.malformedMatches);
        assertEquals(1, report.deletedBotStatistics);
        assertTrue(store.completed);
        assertFalse(store.locked);
        for (Integer count : calls.values()) assertEquals(Integer.valueOf(1), count);
    }

    @Test public void rerunAfterPartialRedisWriteOverwritesRatherThanAdds() {
        MemoryStore store = new MemoryStore();
        store.legacy.add(match(false, 0, team(a), team(b)));
        store.legacy.add(match(true, 0, team(a), team(b)));
        MemoryQualifications qualifications = new MemoryQualifications();
        qualifications.failOnce = b;
        try {
            new MatchWinMigration().run(store, qualifications, uuid -> false);
            fail("Redis failure must prevent completion");
        } catch (IllegalStateException expected) { }
        assertFalse(store.completed);
        assertFalse(store.locked);
        assertEquals(Long.valueOf(2), store.wins.get(a));
        new MatchWinMigration().run(store, qualifications, uuid -> false);
        assertEquals(Long.valueOf(2), store.wins.get(a));
        assertEquals(Long.valueOf(1), qualifications.counts.get(a));
        assertEquals(Long.valueOf(0), qualifications.counts.get(b));
        assertEquals(2, store.legacy.size());
        assertTrue(store.completed);
    }

    @Test public void identityFailureStopsMigrationBeforeCounterReplacementAndClosesCursor() {
        MemoryStore store = new MemoryStore();
        store.legacy.add(match(false, 0, team(a), team(bot)));
        store.wins.put(oldPlayer, 43L);
        MemoryQualifications qualifications = new MemoryQualifications();
        qualifications.counts.put(a, 12L);
        try {
            new MatchWinMigration().run(store, qualifications, uuid -> {
                if (uuid.equals(bot)) throw new IllegalStateException("registry unavailable");
                return false;
            });
            fail("Failed lookup must not be treated as human or malformed match");
        } catch (IllegalStateException expected) { }
        assertEquals(Collections.singletonMap(oldPlayer, 43L), store.wins);
        assertEquals(Long.valueOf(12), qualifications.counts.get(a));
        assertFalse(store.completed);
        assertFalse(store.locked);
        assertEquals(1, store.closedCursors);
    }

    @Test public void completedMigrationNeverOverwritesWinsEarnedAfterCutover() {
        MemoryStore store = new MemoryStore();
        store.completed = true;
        store.wins.put(a, 42L);
        MemoryQualifications qualifications = new MemoryQualifications();
        qualifications.counts.put(a, 17L);
        MatchWinMigration.Report report = new MatchWinMigration().run(store, qualifications,
                uuid -> { throw new AssertionError("No identity scan after completion"); });
        assertTrue(report.alreadyCompleted);
        assertEquals(Long.valueOf(42), store.wins.get(a));
        assertEquals(Long.valueOf(17), qualifications.counts.get(a));
        assertEquals(0, store.archiveCalls);
    }

    @Test public void failureWhileCleaningBotDocumentsCanResumeWithoutDuplicateCounters() {
        MemoryStore store = new MemoryStore();
        store.legacy.add(match(false, 0, team(a), team(b)));
        store.statistics.put(bot, new Document("_id", bot.toString()));
        store.failCleanupOnce = true;
        MemoryQualifications qualifications = new MemoryQualifications();
        try {
            new MatchWinMigration().run(store, qualifications, bot::equals);
            fail("Cleanup failure must prevent completion");
        } catch (IllegalStateException expected) { }
        new MatchWinMigration().run(store, qualifications, bot::equals);
        assertEquals(Long.valueOf(1), store.wins.get(a));
        assertEquals(Long.valueOf(1), qualifications.counts.get(a));
        assertFalse(store.statistics.containsKey(bot));
        assertTrue(store.completed);
    }

    private List<UUID> team(UUID... players) { return Arrays.asList(players); }
    @SafeVarargs private final Document match(boolean ranked, int winner, List<UUID>... teams) {
        List<Document> documents = new ArrayList<>();
        for (List<UUID> team : teams) {
            List<String> ids = new ArrayList<>();
            for (UUID player : team) ids.add(player.toString());
            documents.add(new Document("allMembers", ids));
        }
        return new Document("_id", UUID.randomUUID().toString().substring(0, 7))
                .append("ranked", ranked).append("winner", winner).append("teams", documents);
    }

    static final class MemoryStore implements MatchWinMigration.Store {
        boolean completed, locked, failCleanupOnce;
        int archiveCalls, closedCursors;
        final List<Document> legacy = new ArrayList<>();
        final Map<UUID, Document> statistics = new LinkedHashMap<>();
        final Map<UUID, Long> wins = new LinkedHashMap<>();
        @Override public boolean completed() { return completed; }
        @Override public void lock() { locked = true; }
        @Override public void unlock() { locked = false; }
        @Override public void archive() { archiveCalls++; }
        @Override public Stream<Document> legacyMatches() { return legacy.stream().onClose(() -> closedCursors++); }
        @Override public Stream<Document> playerStatistics() { return new ArrayList<>(statistics.values()).stream(); }
        @Override public void replaceWins(Map<UUID, Long> value) { wins.clear(); wins.putAll(value); }
        @Override public void deleteBotStatistics(UUID uuid) {
            if (failCleanupOnce) { failCleanupOnce = false; throw new IllegalStateException("storage unavailable"); }
            statistics.remove(uuid);
        }
        @Override public void phase(String phase) { }
        @Override public void complete(MatchWinMigration.Report report) { completed = true; }
    }

    static final class MemoryQualifications implements MatchWinMigration.Qualifications {
        UUID failOnce, failDeleteOnce;
        final Map<UUID, Long> counts = new LinkedHashMap<>();
        @Override public Set<UUID> players() { return new LinkedHashSet<>(counts.keySet()); }
        @Override public void set(UUID uuid, long wins) {
            if (uuid.equals(failOnce)) { failOnce = null; throw new IllegalStateException("redis unavailable"); }
            counts.put(uuid, wins);
        }
        @Override public void delete(UUID uuid) {
            if (uuid.equals(failDeleteOnce)) { failDeleteOnce = null; throw new IllegalStateException("redis unavailable"); }
            counts.remove(uuid);
        }
    }
}
