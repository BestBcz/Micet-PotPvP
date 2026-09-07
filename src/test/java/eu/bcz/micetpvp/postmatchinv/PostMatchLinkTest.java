package eu.bcz.micetpvp.postmatchinv;

import eu.bcz.micetpvp.BukkitTestSupport;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.util.MessageConfig;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.craftbukkit.libs.com.google.gson.JsonObject;
import org.junit.*;
import java.util.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PostMatchLinkTest {
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();
    private final Map<UUID, PostMatchPlayer> players = new LinkedHashMap<>();

    @BeforeClass public static void setupBukkit() { BukkitTestSupport.initialize(); }
    @Before public void setup() {
        MicetPvP plugin = BukkitTestSupport.allocate(MicetPvP.class);
        MessageConfig messages = mock(MessageConfig.class);
        when(messages.get(anyString())).thenReturn("Click to view <player>");
        BukkitTestSupport.field(plugin, MicetPvP.class, "messageConfig", messages);
        BukkitTestSupport.field(null, MicetPvP.class, "instance", plugin);
        PostMatchInvLang.reload();
        players.put(alice, player(alice, "SavedAlice"));
        players.put(bob, player(bob, "OfflineBot"));
    }
    @After public void cleanup() { BukkitTestSupport.field(null, MicetPvP.class, "instance", null); }

    private PostMatchPlayer player(UUID id, String name) {
        JsonObject data = new JsonObject();
        data.addProperty("playerUuid", id.toString());
        data.addProperty("lastUsername", name);
        return MicetPvP.getGson().fromJson(data, PostMatchPlayer.class);
    }

    private List<String> commands(Object[] lines) {
        List<String> result = new ArrayList<>();
        for (Object line : lines) {
            if (line instanceof TextComponent[]) {
                for (TextComponent component : (TextComponent[]) line) commands(component, result);
            }
        }
        return result;
    }
    private void commands(BaseComponent component, List<String> result) {
        if (component.getClickEvent() != null) result.add(component.getClickEvent().getValue());
        if (component.getExtra() != null) for (BaseComponent child : component.getExtra()) commands(child, result);
    }

    @Test public void repeatedOpponentsGetDifferentMatchIdsInTheirLinks() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertEquals(Arrays.asList("/_ " + alice + " " + first, "/_ " + bob + " " + first),
                commands(PostMatchInvLang.gen1v1PlayerInvs(first, alice, bob, players)));
        assertEquals(Arrays.asList("/_ " + alice + " " + second, "/_ " + bob + " " + second),
                commands(PostMatchInvLang.gen1v1PlayerInvs(second, alice, bob, players)));
    }

    @Test public void teamSpectatorAndDrawLinksAlsoCarryMatchIdentity() {
        UUID id = UUID.randomUUID();
        MatchTeam winner = new MatchTeam(alice);
        MatchTeam loser = new MatchTeam(bob);
        Set<String> expected = new HashSet<>(Arrays.asList("/_ " + alice + " " + id, "/_ " + bob + " " + id));
        assertEquals(expected, new HashSet<>(commands(PostMatchInvLang.genTeamInvs(id, winner, winner, loser, players))));
        assertEquals(expected, new HashSet<>(commands(PostMatchInvLang.genSpectatorInvs(id, winner, loser, players))));
        assertEquals(expected, new HashSet<>(commands(PostMatchInvLang.genGenericInvs(id, Arrays.asList(winner, loser), players))));
    }
}
