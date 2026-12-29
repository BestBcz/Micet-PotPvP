package eu.bcz.micetpvp.util.hologram;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class LegacyHologramTextTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void readsOldUtf8LinesWithoutEditingTheDatabase() throws Exception {
        var directory = folder.getRoot().toPath();
        var file = directory.resolve("database.yml");
        String raw = """
                welcome:
                  location: world, 6565.439, 84.000, -12.5
                  lines:
                  - '&b测试'
                  - ''
                  - '&3&m----'
                invalid:
                  location: world, NaN, 1, 2
                  lines: [bad]
                old:
                  location: lobby,1,2,3
                  lines: [Welcome]
                """;
        Files.writeString(file, raw);
        Files.writeString(directory.resolve("config.yml"), "space-between-lines: 0.04\n");
        var warnings = new ArrayList<String>();
        var boards = LegacyHologramText.load(directory, warnings::add);
        assertEquals(2, boards.size());
        assertEquals(List.of("&b测试", "", "&3&m----"), boards.get(0).lines());
        assertEquals(-12.5, boards.get(0).z(), 0);
        assertEquals(0.27, boards.get(0).spacing(), 1e-9);
        assertEquals("lobby", boards.get(1).world());
        assertEquals(1, warnings.size());
        assertEquals(raw, Files.readString(file));
    }

    @Test public void missingDatabaseIsOptional() throws Exception {
        var directory = folder.getRoot().toPath();
        assertTrue(LegacyHologramText.load(directory, message -> fail(message)).isEmpty());
        assertFalse(Files.exists(directory.resolve("database.yml")));
    }
}
