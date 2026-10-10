package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Original records are exported to files, never retained in a new Mongo collection. */
class BotStatisticsFileBackups {
    private final Path folder;
    BotStatisticsFileBackups(Path folder) { this.folder = folder; }

    void save(BotStatisticsCleanup.Source source, UUID uuid, Document original) {
        save(source.collection, original);
    }

    void save(String source, Document original) {
        Path file = folder.resolve(fingerprint(source, original) + ".json");
        try {
            Files.createDirectories(folder);
            if (!Files.exists(file)) {
                Document backup = new Document("source", source).append("originalId", original.get("_id"))
                        .append("backedUpAt", new Date()).append("document", original);
                writeAtomic(file, backup.toJson());
            }
            if (!exists(source, original)) throw new IllegalStateException("Invalid statistics backup: " + file);
        } catch (IOException error) { throw new IllegalStateException("Unable to export statistics backup: " + file, error); }
    }

    boolean exists(BotStatisticsCleanup.Source source, Document original) {
        return exists(source.collection, original);
    }

    private boolean exists(String source, Document original) {
        Path file = folder.resolve(fingerprint(source, original) + ".json");
        if (!Files.exists(file)) return false;
        try {
            Document backup = Document.parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            return source.equals(backup.getString("source")) && original.equals(backup.get("document", Document.class));
        } catch (IOException | RuntimeException error) { throw new IllegalStateException("Unable to verify statistics backup: " + file, error); }
    }

    static void writeAtomic(Path file, String contents) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.write(temporary, contents.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temporary); }
    }

    private static String fingerprint(String source, Document document) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest((source + "\n" + document.toJson()).getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte value : hash) result.append(String.format(Locale.ROOT, "%02x", value & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }
}
