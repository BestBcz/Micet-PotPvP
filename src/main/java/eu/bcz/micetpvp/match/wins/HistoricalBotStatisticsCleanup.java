package eu.bcz.micetpvp.match.wins;

import com.mongodb.client.*;
import org.bson.Document;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.*;

/** One-time cleanup plans and progress live in server files, not the player database. */
final class HistoricalBotStatisticsCleanup {
    private final MongoDatabase database;
    private final MongoBotStatisticsCleanupStore documents;
    private final Path folder;

    HistoricalBotStatisticsCleanup(MongoDatabase database, Path folder) {
        this.database = database; this.folder = folder;
        documents = new MongoBotStatisticsCleanupStore(database);
    }

    private Stream<Document> rows(String collection, Document projection) {
        MongoCursor<Document> cursor = database.getCollection(collection).find().projection(projection).batchSize(100).iterator();
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(cursor, Spliterator.ORDERED), false).onClose(cursor::close);
    }

    Document audit(Predicate<String> matcher, Predicate<UUID> identities, Set<UUID> excluded) {
        String id = UUID.randomUUID().toString();
        Path plan = folder.resolve(id + ".jsonl"), temporary = folder.resolve(id + ".jsonl.tmp"), report = folder.resolve(id + ".csv");
        long count = 0, conflicts = 0;
        try {
            Map<UUID, Set<String>> names;
            try (Stream<Document> statistics = rows("playerStatistics", new Document("_id", 1).append("lastUsername", 1));
                 Stream<Document> legacy = rows(MongoMatchWinStore.LEGACY,
                        new Document("teams.allMembers", 1).append("postMatchPlayers", 1))) {
                names = HistoricalBotStatisticsAudit.names(statistics, legacy);
            }
            Files.createDirectories(folder);
            try (BufferedWriter output = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                 BufferedWriter csv = Files.newBufferedWriter(report, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
                csv.write("uuid,names,totalWins,statisticsWins\n");
                for (Map.Entry<UUID, Set<String>> item : names.entrySet()) {
                    if (excluded.contains(item.getKey())) continue;
                    if (!HistoricalBotStatisticsAudit.candidate(item.getValue(), matcher)) {
                        if (item.getValue().stream().anyMatch(matcher)) conflicts++;
                        continue;
                    }
                    identities.test(item.getKey()); // Verify registry availability; do not create old identities.
                    Document wins = find(BotStatisticsCleanup.Source.MATCHES, item.getKey());
                    Document statistics = find(BotStatisticsCleanup.Source.STATISTICS, item.getKey());
                    Document entry = new Document("uuid", item.getKey().toString()).append("names", new ArrayList<>(item.getValue()))
                            .append("fingerprints", new Document("matches", BotStatisticsAuditFiles.fingerprint(wins))
                                    .append("playerStatistics", BotStatisticsAuditFiles.fingerprint(statistics)));
                    output.write(entry.toJson()); output.newLine();
                    Document global = statistics == null ? null : statistics.get("GLOBAL", Document.class);
                    csv.write(item.getKey() + "," + String.join("|", item.getValue()) + ","
                            + (wins == null ? "" : wins.get("wins")) + "," + (global == null ? "" : global.get("WINS")) + "\n");
                    count++;
                }
            }
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temporary, plan, StandardCopyOption.ATOMIC_MOVE);
            return new Document("id", id).append("count", count).append("conflictingNames", conflicts)
                    .append("report", report.toAbsolutePath().toString());
        } catch (IOException | RuntimeException error) {
            try { Files.deleteIfExists(temporary); Files.deleteIfExists(report); }
            catch (IOException cleanupError) { error.addSuppressed(cleanupError); }
            throw new IllegalStateException("Historical bot audit failed", error);
        }
    }

    private Path plan(String id) {
        if (!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException("Invalid audit ID");
        return folder.resolve(id + ".jsonl");
    }

    List<Document> show(String id, int page) {
        try (Stream<String> rows = Files.lines(plan(id), StandardCharsets.UTF_8)) {
            return rows.skip((long) (page - 1) * 20).limit(20).map(Document::parse)
                    .map(entry -> new Document("uuid", entry.getString("uuid")).append("names", entry.get("names")).append("status", "candidate"))
                    .collect(Collectors.toList());
        } catch (IOException error) { throw new IllegalStateException("Audit is missing or incomplete", error); }
    }

    Document apply(String id, MatchWinMigration.Qualifications qualifications, Set<UUID> online) {
        Path plan = plan(id), resultFile = folder.resolve(id + ".result.json"), progressFile = folder.resolve(id + ".progress");
        try (FileChannel lockChannel = FileChannel.open(folder.resolve(id + ".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = lockChannel.tryLock()) {
            if (lock == null) throw new IllegalStateException("This cleanup batch is already running");
            if (Files.exists(resultFile)) {
                Document result = Document.parse(new String(Files.readAllBytes(resultFile), StandardCharsets.UTF_8));
                discardPlan(id);
                return result;
            }
            Map<String, String> done = new LinkedHashMap<>();
            if (Files.exists(progressFile)) try (Stream<String> rows = Files.lines(progressFile, StandardCharsets.UTF_8)) {
                rows.forEach(line -> {
                    String[] parts = line.split(" ");
                    if (parts.length == 2 && ("cleaned".equals(parts[1]) || "changed".equals(parts[1])
                            || "deleting".equals(parts[1]))) done.put(parts[0], parts[1]);
                });
            }
            try (Stream<String> entries = Files.lines(plan, StandardCharsets.UTF_8);
                 FileChannel progress = FileChannel.open(progressFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
                HistoricalBotStatisticsAudit.Store deletions = new HistoricalBotStatisticsAudit.Store() {
                    @Override public Document find(BotStatisticsCleanup.Source source, UUID uuid) { return documents.find(source, uuid); }
                    @Override public boolean deletionStarted(UUID uuid) { return "deleting".equals(done.get(uuid.toString())); }
                    @Override public void beginDeletion(UUID uuid) {
                        if (deletionStarted(uuid)) return;
                        try {
                            appendProgress(progress, uuid.toString(), "deleting");
                            done.put(uuid.toString(), "deleting");
                        } catch (IOException error) { throw new IllegalStateException("Cannot record cleanup progress", error); }
                    }
                    @Override public void deleteSnapshot(BotStatisticsCleanup.Source source, UUID uuid, Document original) {
                        documents.deleteSnapshot(source, uuid, original);
                    }
                };
                Iterator<String> cursor = entries.iterator();
                while (cursor.hasNext()) {
                    Document entry = Document.parse(cursor.next());
                    String player = entry.getString("uuid");
                    if (done.containsKey(player) && !"deleting".equals(done.get(player))) continue;
                    UUID uuid = UUID.fromString(player);
                    HistoricalBotStatisticsAudit.Result result = online.contains(uuid)
                            ? HistoricalBotStatisticsAudit.Result.CHANGED : HistoricalBotStatisticsAudit.apply(entry, deletions);
                    if (result == HistoricalBotStatisticsAudit.Result.CLEANED) {
                        eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.quarantine(uuid);
                        qualifications.delete(uuid);
                    }
                    String status = result == HistoricalBotStatisticsAudit.Result.CLEANED ? "cleaned" : "changed";
                    appendProgress(progress, player, status);
                    done.put(player, status);
                }
            }
            Document result = new Document("cleaned", done.values().stream().filter("cleaned"::equals).count())
                    .append("changed", done.values().stream().filter("changed"::equals).count());
            Set<UUID> bots = new HashSet<>();
            done.forEach((uuid, status) -> { if ("cleaned".equals(status)) bots.add(UUID.fromString(uuid)); });
            deleteLegacy(bots);
            BotStatisticsAuditFiles.writeAtomic(resultFile, result.toJson());
            discardPlan(id);
            return result;
        } catch (IOException | OverlappingFileLockException error) { throw new IllegalStateException("Historical bot cleanup failed; apply the same batch to resume", error); }
    }

    void deleteLegacy(Set<UUID> bots) {
        if (bots.isEmpty()) return;
        List<String> ids = bots.stream().map(UUID::toString).collect(Collectors.toList());
        MongoCollection<Document> legacy = database.getCollection(MongoMatchWinStore.LEGACY);
        try (MongoCursor<Document> cursor = legacy.find(new Document("teams.allMembers", new Document("$in", ids)))
                .batchSize(100).iterator()) {
            while (cursor.hasNext()) {
                Document original = cursor.next();
                Document exact = new Document("_id", original.get("_id")).append("$expr", new Document("$eq",
                        Arrays.asList("$$ROOT", new Document("$literal", original))));
                if (legacy.deleteOne(exact).getDeletedCount() != 1)
                    throw new IllegalStateException("Legacy bot match changed during cleanup; apply the same batch to resume");
            }
        }
    }

    private void discardPlan(String id) throws IOException {
        Files.deleteIfExists(folder.resolve(id + ".jsonl"));
        Files.deleteIfExists(folder.resolve(id + ".csv"));
        Files.deleteIfExists(folder.resolve(id + ".progress"));
    }
    private Document find(BotStatisticsCleanup.Source source, UUID uuid) { return documents.find(source, uuid); }

    private static void appendProgress(FileChannel progress, String player, String status) throws IOException {
        // A newline keeps a torn previous append separate from the next complete record.
        ByteBuffer bytes = StandardCharsets.UTF_8.encode("\n" + player + " " + status + "\n");
        while (bytes.hasRemaining()) progress.write(bytes);
        progress.force(true);
    }
}
