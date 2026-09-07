package eu.bcz.micetpvp.match.history;

import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.UpdateOptions;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MatchHistoryRepositoryTest {
    @SuppressWarnings("unchecked")
    @Test public void retriesUseInsertOnlyUpsertsAndPruneOnlyTheOwnerOverTheLimit() {
        MongoCollection<Document> collection = mock(MongoCollection.class);
        FindIterable<Document> aliceRows = mock(FindIterable.class);
        FindIterable<Document> bobRows = mock(FindIterable.class);
        for (FindIterable<Document> rows : Arrays.asList(aliceRows, bobRows)) {
            when(rows.sort(any(Bson.class))).thenReturn(rows);
            when(rows.skip(27)).thenReturn(rows);
            when(rows.projection(any(Bson.class))).thenReturn(rows);
        }
        when(aliceRows.into(any(ArrayList.class))).thenAnswer(call -> {
            ArrayList<Document> rows = (ArrayList<Document>) call.getArguments()[0];
            rows.add(new Document("_id", "old-match"));
            return rows;
        });
        when(bobRows.into(any(ArrayList.class))).thenAnswer(call -> call.getArguments()[0]);
        when(collection.find(new Document("owners", "alice"))).thenReturn(aliceRows);
        when(collection.find(new Document("owners", "bob"))).thenReturn(bobRows);
        Document document = new Document("_id", "new-match")
                .append("participants", Arrays.asList("alice", "bob")).append("owners", Arrays.asList("alice", "bob"));
        MatchHistoryRepository repository = new MatchHistoryRepository(collection);
        repository.save(document);
        repository.save(document);
        ArgumentCaptor<UpdateOptions> options = ArgumentCaptor.forClass(UpdateOptions.class);
        verify(collection, times(2)).updateOne(eq(new Document("_id", "new-match")),
                eq(new Document("$setOnInsert", document)), options.capture());
        assertTrue(options.getValue().isUpsert());
        verify(collection, times(2)).updateMany(
                new Document("_id", new Document("$in", Collections.singletonList("old-match"))),
                new Document("$pull", new Document("owners", "alice")));
        verify(collection, never()).updateMany(any(Bson.class), eq(new Document("$pull", new Document("owners", "bob"))));
        verify(collection, times(2)).deleteMany(new Document("owners", new Document("$size", 0)));
    }

    @SuppressWarnings("unchecked")
    @Test public void ttlUsesTheAbsoluteExpiryDate() {
        MongoCollection<Document> collection = mock(MongoCollection.class);
        new MatchHistoryRepository(collection).createIndexes();
        ArgumentCaptor<IndexOptions> options = ArgumentCaptor.forClass(IndexOptions.class);
        verify(collection).createIndex(eq(new Document("expiresAt", 1)), options.capture());
        assertEquals(Long.valueOf(0), options.getValue().getExpireAfter(TimeUnit.SECONDS));
    }
}
