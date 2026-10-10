package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Review files store fingerprints and progress, never copies of the original documents. */
final class BotStatisticsAuditFiles {
    private BotStatisticsAuditFiles() { }

    static String fingerprint(Document document) {
        if (document == null) return null;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(document.toJson().getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte value : hash) result.append(String.format(Locale.ROOT, "%02x", value & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }

    static void writeAtomic(Path file, String contents) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.write(temporary, contents.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temporary); }
    }
}
