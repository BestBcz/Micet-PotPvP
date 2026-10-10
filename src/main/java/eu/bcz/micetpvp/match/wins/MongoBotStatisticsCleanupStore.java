package eu.bcz.micetpvp.match.wins;

import com.mongodb.client.*;
import org.bson.Document;
import java.util.*;
import java.util.stream.*;

final class MongoBotStatisticsCleanupStore implements BotStatisticsCleanup.Store {
    private final MongoDatabase database;
    private final BotStatisticsFileBackups backups;
    private final java.util.function.Consumer<Set<UUID>> preparation;

    MongoBotStatisticsCleanupStore(MongoDatabase database, BotStatisticsFileBackups backups) {
        this(database, backups, bots -> { });
    }

    MongoBotStatisticsCleanupStore(MongoDatabase database, BotStatisticsFileBackups backups,
                                   java.util.function.Consumer<Set<UUID>> preparation) {
        this.database = database; this.backups = backups; this.preparation = preparation;
    }

    @Override public void prepare(Set<UUID> bots) { preparation.accept(bots); }

    @Override public Stream<Document> rows(BotStatisticsCleanup.Source source) {
        MongoCursor<Document> cursor = database.getCollection(source.collection).find()
                .projection(new Document("_id", 1)).batchSize(500).iterator();
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(cursor, Spliterator.ORDERED), false)
                .onClose(cursor::close);
    }

    @Override public boolean backupAndDelete(BotStatisticsCleanup.Source source, UUID uuid) {
        Document original = find(source, uuid);
        if (original == null) return false;
        backup(source, uuid, original);
        deleteSnapshot(source, uuid, original);
        return true;
    }

    Document find(BotStatisticsCleanup.Source source, UUID uuid) {
        return database.getCollection(source.collection).find(new Document("_id", uuid.toString())).first();
    }

    void backup(BotStatisticsCleanup.Source source, UUID uuid, Document original) {
        backups.save(source, uuid, original);
    }

    boolean backedUp(BotStatisticsCleanup.Source source, Document original) {
        return backups.exists(source, original);
    }

    void deleteSnapshot(BotStatisticsCleanup.Source source, UUID uuid, Document original) {
        Document exactSnapshot = new Document("_id", uuid.toString()).append("$expr", new Document("$eq",
                Arrays.asList("$$ROOT", new Document("$literal", original))));
        if (database.getCollection(source.collection).deleteOne(exactSnapshot).getDeletedCount() != 1) {
            throw new IllegalStateException("Bot statistics changed during cleanup; retry uuid=" + uuid);
        }
    }

}
