package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.testutil.PostMatchFixture;
import gg.mineral.bot.identity.BotUuid;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.junit.Test;

import java.net.InetAddress;

import static org.mockito.Mockito.*;

public class BotGrimExemptionTest {
    @Test public void botIdentityWithoutAnAuthenticatedRequestGrantsNothing() throws Exception {
        try (var fixture = new PostMatchFixture()) {
            Player player = fixture.player("_ABC123", 0);
            when(player.getUniqueId()).thenReturn(BotUuid.create());
            var listener = new BotDuelListener();
            listener.onBotLogin(new PlayerLoginEvent(player, "localhost", InetAddress.getLoopbackAddress()));
            listener.onBotJoin(new PlayerJoinEvent(player, ""));
            verify(player, never()).addAttachment(fixture.plugin, "grim.exempt", true);
        }
    }

    @Test public void loginAndJoinShareOneAttachmentScopedToTheConnection() throws Exception {
        try (var fixture = new PostMatchFixture()) {
            var handler = BotDuelHandler.getInstance();
            Player bot = fixture.player("_ABC123", 0);
            Player otherLogin = mock(Player.class);
            doReturn(bot.getUniqueId()).when(otherLogin).getUniqueId();
            PermissionAttachment attachment = mock(PermissionAttachment.class);
            when(bot.addAttachment(fixture.plugin, "grim.exempt", true)).thenReturn(attachment);
            try {
                handler.grantAntiCheatBypass(bot);
                handler.grantAntiCheatBypass(bot);
                verify(bot).addAttachment(fixture.plugin, "grim.exempt", true);
                handler.revokeAntiCheatBypass(otherLogin);
                verify(attachment, never()).remove();
                handler.revokeAntiCheatBypass(bot);
                verify(attachment).remove();

                handler.grantAntiCheatBypass(bot);
                handler.revokeAllAntiCheatBypasses();
                verify(attachment, times(2)).remove();
            } finally {
                handler.revokeAllAntiCheatBypasses();
            }
        }
    }
}
