package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.Micet.botduel.BotUsernameRules;
import org.bson.Document;
import org.junit.Test;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.Assert.*;

public class HistoricalBotStatisticsAuditTest {
    private final UUID bot = UUID.randomUUID(), human = UUID.randomUUID(), spectator = UUID.randomUUID();

    @Test public void collectsNamesFromStatisticsAndParticipantSnapshotsWithoutCoreProfiles() {
        Document snapshots = new Document(bot.toString(), new Document("lastUsername", "NOMISPLACEkVE"))
                .append(human.toString(), new Document("lastUsername", "_REAL11"))
                .append(spectator.toString(), new Document("lastUsername", "_ABC123"));
        Document legacy = new Document("teams", Arrays.asList(new Document("allMembers", Arrays.asList(bot.toString())),
                new Document("allMembers", Arrays.asList(human.toString())))).append("postMatchPlayers", snapshots);
        Map<UUID, Set<String>> names = HistoricalBotStatisticsAudit.names(Stream.of(
                new Document("_id", bot.toString()).append("lastUsername", "NOMISPLACEkVE"),
                new Document("_id", human.toString()).append("lastUsername", "HumanRenamed"),
                new Document("_id", "broken").append("lastUsername", "_ABC123")), Stream.of(legacy));
        assertEquals(Collections.singleton("NOMISPLACEkVE"), names.get(bot));
        assertFalse(names.containsKey(spectator));
        assertTrue(HistoricalBotStatisticsAudit.candidate(names.get(bot), name -> BotUsernameRules.matchesLegacy(name, "NOMISPLACE")));
        assertFalse(HistoricalBotStatisticsAudit.candidate(names.get(human), BotUsernameRules::matchesCurrent));
    }

    @Test public void approvedBatchRecordsDeletionIntentThenDeletesWithoutBackupOrIdentity() {
        MemoryStore store = new MemoryStore();
        assertEquals(HistoricalBotStatisticsAudit.Result.CLEANED, HistoricalBotStatisticsAudit.apply(store.entry(), store));
        assertEquals(Arrays.asList("start", "delete:matches", "delete:playerStatistics"), store.operations);
        assertTrue(store.current.isEmpty());
        assertTrue(store.started);
    }

    @Test public void changedStatisticsSkipWholePlayerWithoutAnyDeletion() {
        MemoryStore store = new MemoryStore();
        Document entry = store.entry();
        store.current.put(BotStatisticsCleanup.Source.STATISTICS, new Document("_id", bot.toString()).append("lastUsername", "HumanNow"));
        assertEquals(HistoricalBotStatisticsAudit.Result.CHANGED, HistoricalBotStatisticsAudit.apply(entry, store));
        assertTrue(store.operations.isEmpty());
        assertEquals(2, store.current.size());
    }

    @Test public void failedDeletionJournalKeepsBothOriginals() {
        MemoryStore store = new MemoryStore();
        store.failJournal = true;
        try { HistoricalBotStatisticsAudit.apply(store.entry(), store); fail("Cannot delete before progress is durable"); }
        catch (IllegalStateException expected) { }
        assertEquals(2, store.current.size());
        assertTrue(store.operations.isEmpty());
    }

    @Test public void interruptedDeletionResumesFromProgressWithoutBackupsOrIdentityRegistration() {
        MemoryStore store = new MemoryStore();
        Document entry = store.entry();
        store.failDelete = true;
        try { HistoricalBotStatisticsAudit.apply(entry, store); fail("Must report interrupted cleanup"); }
        catch (IllegalStateException expected) { }
        assertFalse(store.current.containsKey(BotStatisticsCleanup.Source.MATCHES));
        assertEquals(HistoricalBotStatisticsAudit.Result.CLEANED, HistoricalBotStatisticsAudit.apply(entry, store));
        assertTrue(store.current.isEmpty());
        assertEquals(Arrays.asList("start", "delete:matches", "delete:playerStatistics"), store.operations);
    }

    @Test public void disappearanceWithoutRecordedIntentIsNotAssumedToBeOurDeletion() {
        MemoryStore store = new MemoryStore();
        Document entry = store.entry();
        store.current.remove(BotStatisticsCleanup.Source.MATCHES);
        assertEquals(HistoricalBotStatisticsAudit.Result.CHANGED, HistoricalBotStatisticsAudit.apply(entry, store));
        assertTrue(store.operations.isEmpty());
    }

    @Test public void existingSnapshotReviewPlansRemainUsableWithoutBackupFiles() {
        MemoryStore store = new MemoryStore();
        Document entry = new Document("uuid", bot.toString())
                .append("matches", store.current.get(BotStatisticsCleanup.Source.MATCHES))
                .append("playerStatistics", store.current.get(BotStatisticsCleanup.Source.STATISTICS));
        assertEquals(HistoricalBotStatisticsAudit.Result.CLEANED, HistoricalBotStatisticsAudit.apply(entry, store));
        assertTrue(store.current.isEmpty());
        assertEquals(Arrays.asList("start", "delete:matches", "delete:playerStatistics"), store.operations);
    }

    @Test public void bothStreamsCloseEvenIfStatisticsReadFails() {
        int[] closed = {0};
        try {
            HistoricalBotStatisticsAudit.names(Stream.<Document>generate(() -> { throw new IllegalStateException("read failed"); })
                    .limit(1).onClose(() -> closed[0]++), Stream.<Document>empty().onClose(() -> closed[0]++));
            fail("Read failure must propagate");
        } catch (IllegalStateException expected) { }
        assertEquals(2, closed[0]);
    }

    private final class MemoryStore implements HistoricalBotStatisticsAudit.Store {
        final Map<BotStatisticsCleanup.Source, Document> current = new EnumMap<>(BotStatisticsCleanup.Source.class);
        final List<String> operations = new ArrayList<>();
        boolean failJournal, failDelete, started;
        MemoryStore() {
            current.put(BotStatisticsCleanup.Source.MATCHES, new Document("_id", bot.toString()).append("wins", 500L));
            current.put(BotStatisticsCleanup.Source.STATISTICS, new Document("_id", bot.toString()).append("lastUsername", "BOT_BUILDUHCFR5"));
        }
        Document entry() {
            return new Document("uuid", bot.toString()).append("names", Arrays.asList("BOT_BUILDUHCFR5"))
                    .append("fingerprints", new Document("matches", BotStatisticsAuditFiles.fingerprint(current.get(BotStatisticsCleanup.Source.MATCHES)))
                            .append("playerStatistics", BotStatisticsAuditFiles.fingerprint(current.get(BotStatisticsCleanup.Source.STATISTICS))));
        }
        public Document find(BotStatisticsCleanup.Source source, UUID uuid) { return current.get(source); }
        public boolean deletionStarted(UUID uuid) { return started; }
        public void beginDeletion(UUID uuid) {
            if (started) return;
            if (failJournal) throw new IllegalStateException("progress storage unavailable");
            operations.add("start"); started = true;
        }
        public void deleteSnapshot(BotStatisticsCleanup.Source source, UUID uuid, Document original) {
            if (failDelete && source == BotStatisticsCleanup.Source.STATISTICS) { failDelete = false; throw new IllegalStateException("delete failed"); }
            operations.add("delete:" + source.collection); current.remove(source);
        }
    }
}
