package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class HelpCommandTest {
    @Test public void packagedFooterMatchesTheCurrentRevision() throws Exception {
        try (var stream = getClass().getResourceAsStream("/messages.yml")) {
            assertNotNull(stream);
            var yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
            assertTrue(yaml.getStringList("help.footer").contains(" &7▪ &bMicet &7- &f" + MicetPvPLang.REVISION));
        }
    }

    @Test public void existingFooterUsesCurrentRevisionWithoutChangingCustomText() throws Exception {
        try (var fixture = new PostMatchFixture()) {
            var viewer = fixture.player("Reader", 0);
            var messages = fixture.plugin.getMessageConfig();
            for (String prefix : List.of("REV", "REv", "rev")) {
                String label = " §7▪ §bMicet §7- §f";
                String custom = " §7▪ §bQQ群 §7- §f1076097032";
                when(messages.getList("help.footer")).thenReturn(List.of(label + prefix + 2, custom));
                HelpCommand.help(viewer);
            }
            verify(viewer, times(3)).sendMessage(" §7▪ §bMicet §7- §fREv3");
            verify(viewer, times(3)).sendMessage(" §7▪ §bQQ群 §7- §f1076097032");
        }
    }
}
