package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.Assert.*;

public class BotStatisticsFileBackupsTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void exportsLongValuesAndDeduplicatesIdenticalOriginalsWithoutMongoWrites() throws Exception {
        Path folder = temporary.newFolder().toPath();
        BotStatisticsFileBackups backups = new BotStatisticsFileBackups(folder);
        UUID bot = UUID.randomUUID();
        Document original = new Document("_id", bot.toString()).append("wins", 5000000000L).append("date", new Date(500L));
        backups.save(BotStatisticsCleanup.Source.MATCHES, bot, original);
        backups.save(BotStatisticsCleanup.Source.MATCHES, bot, original);
        assertTrue(backups.exists(BotStatisticsCleanup.Source.MATCHES, original));
        try (Stream<Path> files = Files.list(folder)) { assertEquals(1, files.count()); }
        assertFalse(backups.exists(BotStatisticsCleanup.Source.STATISTICS, original));
    }

    @Test public void invalidBackupCannotAuthorizeDeletion() throws Exception {
        Path folder = temporary.newFolder().toPath();
        BotStatisticsFileBackups backups = new BotStatisticsFileBackups(folder);
        UUID bot = UUID.randomUUID();
        Document original = new Document("_id", bot.toString()).append("wins", 50L);
        backups.save(BotStatisticsCleanup.Source.MATCHES, bot, original);
        Path backup;
        try (Stream<Path> files = Files.list(folder)) { backup = files.findFirst().get(); }
        Files.write(backup, "broken".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try { backups.save(BotStatisticsCleanup.Source.MATCHES, bot, original); fail("Corrupt backup must stop cleanup"); }
        catch (IllegalStateException expected) { }
    }
}
