package eu.bcz.micetpvp.match.wins;

import com.mongodb.client.*;
import com.mongodb.client.result.DeleteResult;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.*;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import java.util.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MongoBotStatisticsCleanupStoreTest {
    private final UUID bot = UUID.randomUUID();
    private MongoCollection<Document> originals;
    private FindIterable<Document> found;
    private MongoBotStatisticsCleanupStore store;
    private final Document original = new Document("_id", bot.toString()).append("wins", 500L);

    @SuppressWarnings("unchecked") @Before public void setup() {
        MongoDatabase database = mock(MongoDatabase.class);
        originals = mock(MongoCollection.class);
        found = mock(FindIterable.class);
        when(database.getCollection("matches")).thenReturn(originals);
        when(originals.find(any(Bson.class))).thenReturn(found);
        when(found.first()).thenReturn(original);
        when(originals.deleteOne(any(Bson.class))).thenReturn(DeleteResult.acknowledged(1));
        store = new MongoBotStatisticsCleanupStore(database);
    }

    @Test public void deletesOnlyTheExactDocumentReadWithoutBackup() {
        assertTrue(store.delete(BotStatisticsCleanup.Source.MATCHES, bot));
        ArgumentCaptor<Bson> deletion = ArgumentCaptor.forClass(Bson.class);
        InOrder order = inOrder(originals);
        order.verify(originals).find(any(Bson.class));
        order.verify(originals).deleteOne(deletion.capture());
        assertEquals(bot.toString(), ((Document) deletion.getValue()).getString("_id"));
        Document expression = ((Document) deletion.getValue()).get("$expr", Document.class);
        assertEquals(Arrays.asList("$$ROOT", new Document("$literal", original)), expression.get("$eq"));
    }

    @Test public void sourceReadFailureNeverDeletesTheSource() {
        when(found.first()).thenThrow(new IllegalStateException("read unavailable"));
        try {
            store.delete(BotStatisticsCleanup.Source.MATCHES, bot);
            fail("Read failure must stop deletion");
        } catch (IllegalStateException expected) { }
        verify(originals, never()).deleteOne(any(Bson.class));
    }

    @Test public void changedDocumentIsRetainedAndCleanupMustBeRetried() {
        when(originals.deleteOne(any(Bson.class))).thenReturn(DeleteResult.acknowledged(0));
        try {
            store.delete(BotStatisticsCleanup.Source.MATCHES, bot);
            fail("Snapshot mismatch must not be reported as success");
        } catch (IllegalStateException expected) { }
        verify(originals).deleteOne(any(Bson.class));
    }

    @Test public void missingSourceIsAnIdempotentNoOp() {
        when(found.first()).thenReturn(null);
        assertFalse(store.delete(BotStatisticsCleanup.Source.MATCHES, bot));
        verify(originals, never()).deleteOne(any(Bson.class));
    }
}
