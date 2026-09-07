package eu.bcz.micetpvp.match.history;

import org.bson.Document;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class HistoryDocumentsTest {
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();
    private final UUID spectator = UUID.randomUUID();
    private final long now = 1_800_000_000_000L;

    private Document record(int id, long endedAt, UUID... owners) {
        List<String> ids = new ArrayList<>();
        for (UUID owner : owners) ids.add(owner.toString());
        return new Document("_id", new UUID(0, id).toString())
                .append("endedAt", new Date(endedAt))
                .append("expiresAt", new Date(endedAt + MatchHistoryRecord.RETENTION_MILLIS))
                .append("owners", ids).append("participants", new ArrayList<>(ids))
                .append("spectators", Arrays.asList(spectator.toString(), alice.toString()));
    }

    @Test public void twentyEighthMatchEvictsOnlyTheBusyPlayersOwnership() {
        Map<String, Document> records = new LinkedHashMap<>();
        Document shared = record(1, now - 100, alice, bob);
        records.put(shared.getString("_id"), shared);
        for (int i = 2; i <= 28; i++) {
            Document next = record(i, now - 100 + i, alice);
            records.put(next.getString("_id"), next);
        }
        HistoryDocuments.trim(records, now);
        assertEquals(27, HistoryDocuments.recent(records.values(), alice, now).size());
        assertEquals(1, HistoryDocuments.recent(records.values(), bob, now).size());
        assertFalse(HistoryDocuments.canView(records.get(shared.getString("_id")), alice, now));
        assertTrue(HistoryDocuments.canView(records.get(shared.getString("_id")), bob, now));
        assertTrue(HistoryDocuments.canView(records.get(shared.getString("_id")), spectator, now));
        assertFalse(HistoryDocuments.canView(records.get(shared.getString("_id")), UUID.randomUUID(), now));
        assertEquals(new UUID(0, 28).toString(), HistoryDocuments.recent(records.values(), alice, now).get(0).getString("_id"));
        // Trimming must not mutate a document already in an in-flight database write.
        assertTrue(HistoryDocuments.ids(shared, "owners").contains(alice.toString()));
    }

    @Test public void recordIsDeletedAfterBothOwnersExceedTheLimit() {
        Map<String, Document> records = new LinkedHashMap<>();
        for (int i = 1; i <= 28; i++) {
            Document document = record(i, now - 100 + i, alice, bob);
            records.put(document.getString("_id"), document);
        }
        HistoryDocuments.trim(records, now);
        assertEquals(27, records.size());
        assertFalse(records.containsKey(new UUID(0, 1).toString()));
        HistoryDocuments.trim(records, now);
        assertEquals(27, records.size());
    }

    @Test public void sevenDaysIsAnExclusiveBoundaryEvenBeforeTtlDeletion() {
        Document expired = record(1, now - MatchHistoryRecord.RETENTION_MILLIS, alice);
        assertTrue(HistoryDocuments.canView(expired, alice, now - 1));
        assertFalse(HistoryDocuments.canView(expired, alice, now));
        assertFalse(HistoryDocuments.canView(expired, spectator, now));
        Map<String, Document> records = new HashMap<>();
        records.put(expired.getString("_id"), expired);
        HistoryDocuments.trim(records, now);
        assertTrue(records.isEmpty());
    }

    @Test public void equalTimestampsAreOrderedDeterministicallyAndReplayDoesNotDuplicate() {
        Map<String, Document> records = new HashMap<>();
        for (int i = 1; i <= 28; i++) {
            Document document = record(i, now, alice);
            records.put(document.getString("_id"), document);
            records.put(document.getString("_id"), Document.parse(document.toJson()));
        }
        HistoryDocuments.trim(records, now);
        assertEquals(27, records.size());
        assertFalse(records.containsKey(new UUID(0, 1).toString()));
    }

    @Test public void watchingMatchesNeverAddsThemToPersonalHistory() {
        Document document = record(1, now, alice, bob);
        assertTrue(HistoryDocuments.canView(document, spectator, now));
        assertTrue(HistoryDocuments.recent(Collections.singleton(document), spectator, now).isEmpty());
    }
}
