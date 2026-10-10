package eu.bcz.micetpvp.match.history;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.UpdateOptions;
import org.bson.Document;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Called on the history worker, never on the server tick thread. */
public final class MatchHistoryRepository {
    private final MongoCollection<Document> collection;

    public MatchHistoryRepository(MongoCollection<Document> collection) { this.collection = collection; }

    public void createIndexes() {
        collection.createIndex(new Document("owners", 1).append("endedAt", -1).append("_id", -1));
        collection.createIndex(new Document("expiresAt", 1), new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    public void save(Document document) {
        if (!BotHistoryPolicy.shouldPersist(document)) return;
        eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(BotHistoryPolicy.participants(document), () -> {
        // A retry must not restore owners already removed by a newer match.
        collection.updateOne(new Document("_id", document.getString("_id")),
                new Document("$setOnInsert", document), new UpdateOptions().upsert(true));
        for (String owner : HistoryDocuments.ids(document, "participants")) {
            List<Document> excess = collection.find(new Document("owners", owner))
                    .sort(new Document("endedAt", -1).append("_id", -1)).skip(MatchHistoryRecord.LIMIT)
                    .projection(new Document("_id", 1)).into(new ArrayList<>());
            if (!excess.isEmpty()) {
                List<String> ids = new ArrayList<>();
                for (Document row : excess) ids.add(row.getString("_id"));
                collection.updateMany(new Document("_id", new Document("$in", ids)),
                        new Document("$pull", new Document("owners", owner)));
            }
        }
        collection.deleteMany(new Document("owners", new Document("$size", 0)));
        });
    }

    public List<Document> recent(UUID owner, long now) {
        return collection.find(new Document("owners", owner.toString())
                        .append("expiresAt", new Document("$gt", new Date(now))))
                .sort(new Document("endedAt", -1).append("_id", -1))
                .limit(MatchHistoryRecord.LIMIT).into(new ArrayList<>());
    }

    public Document find(UUID id) { return collection.find(new Document("_id", id.toString())).first(); }
}
