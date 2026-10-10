package eu.bcz.micetpvp.match.wins;

import com.mongodb.MongoNamespace;
import com.mongodb.MongoWriteException;
import com.mongodb.client.*;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.util.MongoUtils;
import org.bson.Document;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.*;

final class MongoMatchWinStore implements MatchWinMigration.Store {
    static final String LEGACY = "matchesLegacy_v1";
    static final String MIGRATION = "matches-win-counters-v1";
    private final MongoDatabase database;
    private final MongoCollection<Document> matches, migrations;
    private final String owner = UUID.randomUUID().toString();
    private long renewedAt;

    MongoMatchWinStore(MongoDatabase database) {
        this.database = database;
        matches = database.getCollection(MatchHandler.MONGO_COLLECTION_NAME);
        migrations = database.getCollection("micetPvPMigrations");
    }

    @Override public boolean completed() {
        Document state = migrations.find(new Document("_id", MIGRATION)).first();
        return state != null && Boolean.TRUE.equals(state.getBoolean("completed"));
    }

    @Override public void lock() {
        try { migrations.insertOne(new Document("_id", MIGRATION).append("completed", false)); }
        catch (MongoWriteException duplicate) { if (duplicate.getError().getCode() != 11000) throw duplicate; }
        long now = System.currentTimeMillis();
        Document filter = new Document("_id", MIGRATION).append("completed", new Document("$ne", true))
                .append("$or", Arrays.asList(new Document("owner", new Document("$exists", false)),
                        new Document("leaseUntil", new Document("$lte", new Date(now)))));
        Document state = migrations.findOneAndUpdate(filter,
                new Document("$set", new Document("owner", owner).append("leaseUntil", lease(now))),
                new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER));
        if (state == null) throw new IllegalStateException("Win migration is already running or has just completed; restart to retry.");
        renewedAt = now;
    }

    private Date lease(long now) { return new Date(now + TimeUnit.MINUTES.toMillis(5)); }

    @Override public void heartbeat() {
        long now = System.currentTimeMillis();
        if (now - renewedAt < TimeUnit.SECONDS.toMillis(30)) return;
        updateState(new Document("$set", new Document("leaseUntil", lease(now))));
        renewedAt = now;
    }

    private void updateState(Document update) {
        if (migrations.updateOne(new Document("_id", MIGRATION).append("owner", owner), update).getMatchedCount() != 1) {
            throw new IllegalStateException("Lost win migration ownership");
        }
    }

    @Override public void phase(String phase) {
        heartbeat();
        updateState(new Document("$set", new Document("phase", phase)));
    }

    @Override public void archive() {
        List<String> collections = database.listCollectionNames().into(new ArrayList<>());
        if (!collections.contains(LEGACY) && collections.contains(MatchHandler.MONGO_COLLECTION_NAME)) {
            Document first = matches.find().first();
            if (first != null && first.containsKey("wins") && !first.containsKey("teams")) {
                throw new IllegalStateException("Existing win counters have no migration marker; refusing to overwrite them.");
            }
            matches.renameCollection(new MongoNamespace(database.getName(), LEGACY));
        } else if (collections.contains(LEGACY)
                && matches.find(new Document("teams", new Document("$exists", true))).first() != null) {
            throw new IllegalStateException("Both matches and its legacy backup contain match archives.");
        }
        phase("archived");
    }

    private Stream<Document> rows(MongoCollection<Document> collection) {
        MongoCursor<Document> cursor = collection.find().batchSize(500).iterator();
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(cursor, Spliterator.ORDERED), false)
                .onClose(cursor::close);
    }

    @Override public Stream<Document> legacyMatches() { return rows(database.getCollection(LEGACY)); }
    @Override public Stream<Document> playerStatistics() { return rows(database.getCollection("playerStatistics")); }

    @Override public void replaceWins(Map<UUID, Long> wins) {
        heartbeat();
        matches.deleteMany(new Document());
        for (Map.Entry<UUID, Long> entry : wins.entrySet()) {
            heartbeat();
            String uuid = entry.getKey().toString();
            eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(entry.getKey(), () ->
                    matches.replaceOne(new Document("_id", uuid), new Document("_id", uuid).append("wins", entry.getValue()),
                            MongoUtils.UPSERT_OPTIONS));
        }
    }

    @Override public void deleteBotStatistics(UUID uuid) {
        database.getCollection("playerStatistics").deleteOne(new Document("_id", uuid.toString()));
    }

    @Override public void complete(MatchWinMigration.Report report) {
        updateState(new Document("$set", new Document("completed", true).append("phase", "completed")
                .append("completedAt", new Date()).append("matches", report.matches)
                .append("excludedBotMatches", report.botMatches).append("malformedMatches", report.malformedMatches)
                .append("deletedBotStatistics", report.deletedBotStatistics)));
    }

    @Override public void unlock() {
        migrations.updateOne(new Document("_id", MIGRATION).append("owner", owner),
                new Document("$unset", new Document("owner", "").append("leaseUntil", "")));
    }
}
