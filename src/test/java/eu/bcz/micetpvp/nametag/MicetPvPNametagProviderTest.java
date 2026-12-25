package eu.bcz.micetpvp.nametag;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.event.*;
import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchKind;
import eu.bcz.micetpvp.pvpclasses.pvpclasses.ArcherClass;
import me.activated.core.api.player.PlayerData;
import me.activated.core.api.rank.RankData;
import me.activated.core.commons.disguise.player.DisguiseData;
import me.activated.core.commons.player.PlayerManagement;
import me.activated.core.commons.tag.TagManagement;
import me.activated.core.plugin.AquaCore;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.kit;
import static eu.bcz.micetpvp.testutil.MatchFixtures.match;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class MicetPvPNametagProviderTest {

    private Object previousPlugin;
    private AquaCore previousAquaCore;
    private MicetPvP plugin;
    private KitType testKit;
    private final Map<UUID, Match> playing = new HashMap<>();
    private final Map<UUID, Match> spectating = new HashMap<>();
    private final Map<UUID, UUID> following = new HashMap<>();
    private final Map<UUID, PlayerData> aquaPlayers = new HashMap<>();
    private EventManager eventManager;
    private Player alice, bob, carol;

    @Before
    public void setUp() throws Exception {
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        previousAquaCore = AquaCore.INSTANCE;

        testKit = kit();
        plugin = allocate(MicetPvP.class);
        field(MicetPvP.class, "instance").set(null, plugin);

        MatchHandler matchHandler = allocate(MatchHandler.class);
        set(matchHandler, "playingMatchCache", playing);
        set(matchHandler, "spectatingMatchCache", spectating);
        set(plugin, "matchHandler", matchHandler);

        FollowHandler followHandler = allocate(FollowHandler.class);
        set(followHandler, "followingData", following);
        set(plugin, "followHandler", followHandler);

        eventManager = new EventManager(plugin, EventConfig.loadBundledDefault(), System::currentTimeMillis, null);
        set(plugin, "eventManager", eventManager);

        AquaCore aquaCore = allocate(AquaCore.class);
        PlayerManagement playerManagement = allocate(PlayerManagement.class);
        set(playerManagement, "playerData", aquaPlayers);
        aquaCore.setPlayerManagement(playerManagement);
        AquaCore.INSTANCE = aquaCore;

        alice = mockPlayer("Alice", true);
        bob = mockPlayer("Bob", true);
        carol = mockPlayer("Carol", true);
    }

    @After
    public void tearDown() throws Exception {
        ArcherClass.getMarkedPlayers().remove("Alice");
        ArcherClass.getMarkedPlayers().remove("Bob");
        ArcherClass.getMarkedPlayers().remove("Carol");
        if (eventManager != null) eventManager.shutdown();
        AquaCore.INSTANCE = previousAquaCore;
        field(MicetPvP.class, "instance").set(null, previousPlugin);
    }

    @Test
    public void resolveLobbyNameStyleRespectsFollowPriorityCustomColorAndDefaultGreen() {
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.resolveLobbyNameStyle(false, null));
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.resolveLobbyNameStyle(false, ""));
        assertEquals("\u00a74\u00a7l\u00a7o", MicetPvPNametagProvider.resolveLobbyNameStyle(false, "\u00a74\u00a7l\u00a7o"));
        assertEquals(ChatColor.AQUA.toString(), MicetPvPNametagProvider.resolveLobbyNameStyle(true, "\u00a74\u00a7l\u00a7o"));
        assertEquals(ChatColor.AQUA.toString(), MicetPvPNametagProvider.resolveLobbyNameStyle(true, null));
    }

    @Test
    public void lobbyUsesAquaCoreCustomColorWhileFollowDisguisePermissionBotAndResetFallbackCleanly() throws Exception {
        PlayerData aliceData = aquaData(alice, ChatColor.DARK_RED, true, true);
        aquaPlayers.put(alice.getUniqueId(), aliceData);

        assertEquals("\u00a74\u00a7l\u00a7o", MicetPvPNametagProvider.getNameColorStyle(alice, bob));

        // /follow highlight takes precedence over /color in lobby.
        following.put(bob.getUniqueId(), alice.getUniqueId());
        assertEquals(ChatColor.AQUA.toString(), MicetPvPNametagProvider.getNameColorStyle(alice, bob));
        following.clear();

        // Disguise suppresses real /color and restores lobby default green.
        aliceData.setDisguiseData(new DisguiseData("Default", "Steve", "Steve", null, 0L));
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.getNameColorStyle(alice, bob));
        aliceData.setDisguiseData(null);

        // Missing permission suppresses /color.
        when(alice.hasPermission("aqua.command.color")).thenReturn(false);
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.getNameColorStyle(alice, bob));
        when(alice.hasPermission("aqua.command.color")).thenReturn(true);
        assertEquals("\u00a74\u00a7l\u00a7o", MicetPvPNametagProvider.getNameColorStyle(alice, bob));

        // Bots never pick up /color.
        Player bot = mockPlayer("BotUser", true);
        BotStoragePolicy.quarantine(bot.getUniqueId());
        aquaPlayers.put(bot.getUniqueId(), aquaData(bot, ChatColor.GOLD, true, false));
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.getNameColorStyle(bot, bob));

        // Reset restores lobby default green.
        aliceData.setNameColor(null);
        aliceData.setNameColorBold(false);
        aliceData.setNameColorItalic(false);
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.getNameColorStyle(alice, bob));
    }

    @Test
    public void matchAndActiveEventAlwaysUseQlibMicetPvPColorsAndIgnoreCustomColor() throws Exception {
        aquaPlayers.put(alice.getUniqueId(), aquaData(alice, ChatColor.GOLD, true, false));
        aquaPlayers.put(bob.getUniqueId(), aquaData(bob, ChatColor.LIGHT_PURPLE, false, true));
        aquaPlayers.put(carol.getUniqueId(), aquaData(carol, ChatColor.AQUA, true, true));

        Match duel = match(testKit, new MatchContext(MatchKind.SOLO_QUEUE), false, -1,
                Collections.singletonList(alice.getUniqueId()),
                Collections.singletonList(bob.getUniqueId()));
        set(duel, "spectators", new HashSet<>(Collections.singleton(carol.getUniqueId())));
        playing.put(alice.getUniqueId(), duel);
        playing.put(bob.getUniqueId(), duel);
        spectating.put(carol.getUniqueId(), duel);

        // Fighters see teammate/self green and opponent red.
        assertEquals(ChatColor.GREEN.toString(), MicetPvPNametagProvider.getNameColorStyle(alice, alice));
        assertEquals(ChatColor.RED.toString(), MicetPvPNametagProvider.getNameColorStyle(bob, alice));

        // Archer mark overrides enemy color to yellow.
        ArcherClass.getMarkedPlayers().put(bob.getName(), System.currentTimeMillis() + 10_000L);
        assertEquals(ChatColor.YELLOW.toString(), MicetPvPNametagProvider.getNameColorStyle(bob, alice));
        ArcherClass.getMarkedPlayers().remove(bob.getName());

        // Spectator is gray to fighters and sees team 1 pink / team 2 aqua.
        assertEquals(ChatColor.GRAY.toString(), MicetPvPNametagProvider.getNameColorStyle(carol, alice));
        assertEquals(ChatColor.LIGHT_PURPLE.toString(), MicetPvPNametagProvider.getNameColorStyle(alice, carol));
        assertEquals(ChatColor.AQUA.toString(), MicetPvPNametagProvider.getNameColorStyle(bob, carol));

        // Returning to lobby restores custom /color immediately.
        playing.clear();
        spectating.clear();
        assertEquals("\u00a76\u00a7l", MicetPvPNametagProvider.getNameColorStyle(alice, bob));
        assertEquals("\u00a7d\u00a7o", MicetPvPNametagProvider.getNameColorStyle(bob, alice));

        // Active unified Event suppresses /color and applies mode team color until ended.
        EventSession session = new EventSession(1, eventManager, EventType.SUMO, EventScope.PUBLIC,
                alice.getUniqueId(), "Alice", null, EventOptions.builder().build(), new SumoMode());
        session.setState(EventState.RUNNING);
        session.registerParticipantInternal(alice.getUniqueId());
        session.registerParticipantInternal(bob.getUniqueId());

        String eventStyle = MicetPvPNametagProvider.getNameColorStyle(alice, bob);
        assertNotEquals("\u00a76\u00a7l", eventStyle);

        session.setState(EventState.ENDED);
        assertEquals("\u00a76\u00a7l", MicetPvPNametagProvider.getNameColorStyle(alice, bob));
    }

    @Test
    public void formatPrefixAndSuffixEnforces16CharClientProtocolLimitWithoutSpillingIntoSuffix() {
        String[] normal = MicetPvPNametagProvider.formatPrefixAndSuffix("\u00a76[\u00a76VIP]", "\u00a74\u00a7l\u00a7o", "");
        assertEquals("\u00a76[\u00a76VIP]\u00a74\u00a7l\u00a7o", normal[0]);
        assertEquals(15, normal[0].length());
        assertEquals("", normal[1]);

        // Reproduces real 19-char prefix ("§7[§8Parkour§7]" (15) + "§4§l" (4) = 19 > 16).
        // Must clamp to <= 16, preserve closing bracket ']', keep name style intact, and never spill into suffix.
        String[] parkourBold = MicetPvPNametagProvider.formatPrefixAndSuffix(
                "\u00a77[\u00a78Parkour\u00a77]", "\u00a74\u00a7l", "\u00a7d\u273f");
        assertTrue(parkourBold[0].length() <= 16);
        assertEquals("\u00a77[\u00a78Park\u00a77]\u00a74\u00a7l", parkourBold[0]);
        assertTrue("Name style must remain intact at the end of prefix", parkourBold[0].endsWith("\u00a74\u00a7l"));
        assertFalse(parkourBold[0].endsWith("\u00a7"));
        assertEquals("Prefix overflow must never spill into suffix", "\u00a7d\u273f", parkourBold[1]);

        // Redundant duplicate color codes are compacted when overflowing so the full tag fits cleanly.
        String[] redundantColors = MicetPvPNametagProvider.formatPrefixAndSuffix(
                "\u00a76[\u00a76Parkour]", "\u00a74\u00a7l", "");
        assertEquals("\u00a76[Parkour]\u00a74\u00a7l", redundantColors[0]);
        assertEquals(15, redundantColors[0].length());

        // Split right before a trailing color code (overridden by following name style) drops redundant trailing color.
        String boundaryColor = "\u00a7a" + "xxxxxxx" + "\u00a7b";
        assertEquals(11, boundaryColor.length());
        String[] boundary = MicetPvPNametagProvider.formatPrefixAndSuffix(boundaryColor, "\u00a74\u00a7l\u00a7o", "");
        assertEquals(15, boundary[0].length());
        assertEquals("\u00a7a" + "xxxxxxx" + "\u00a74\u00a7l\u00a7o", boundary[0]);
        assertEquals("", boundary[1]);

        // Oversized suffix (19 chars) must be clamped cleanly to <= 16 without trailing '§'.
        String longSuffix = "\u00a7b[Fireball Fight!]";
        assertEquals(19, longSuffix.length());
        String[] clampedSuffix = MicetPvPNametagProvider.formatPrefixAndSuffix("", "\u00a7a", longSuffix);
        assertEquals("\u00a7a", clampedSuffix[0]);
        assertTrue(clampedSuffix[1].length() <= 16);
        assertFalse(clampedSuffix[1].endsWith("\u00a7"));
    }

    @Test
    public void aquaCoreSuffixCombinesEquippedNameTagSuffixAndRankSuffixCleanly() throws Exception {
        TagManagement tagManagement = mock(TagManagement.class);
        when(tagManagement.getNameTagSuffix(alice)).thenReturn("\u00a7d\u273f\u00a7r ");
        AquaCore.INSTANCE.setTagManagement(tagManagement);

        PlayerData aliceData = mock(PlayerData.class);
        RankData micetPlus = mock(RankData.class);
        when(micetPlus.isDefaultRank()).thenReturn(false);
        when(micetPlus.getSuffix()).thenReturn("");
        when(aliceData.getHighestRank()).thenReturn(micetPlus);
        aquaPlayers.put(alice.getUniqueId(), aliceData);

        assertEquals("\u00a7d\u273f", MicetPvPNametagProvider.getAquaCoreSuffix(alice));

        // Out of queue: display AquaCore nametag suffix alongside prefix
        String outOfQueueSuffix = MicetPvPNametagProvider.selectSuffix(
                MicetPvPNametagProvider.getAquaCoreSuffix(alice), "");
        String[] outOfQueue = MicetPvPNametagProvider.formatPrefixAndSuffix("\u00a79\u263e", "\u00a7b", outOfQueueSuffix);
        assertEquals("\u00a79\u263e\u00a7b", outOfQueue[0]);
        assertEquals("\u00a7d\u273f", outOfQueue[1]);

        // In queue: temporarily hide AquaCore nametag suffix and show only queue suffix
        String inQueueSuffix = MicetPvPNametagProvider.selectSuffix(
                MicetPvPNametagProvider.getAquaCoreSuffix(alice), "\u00a7b[NoDebuff]");
        String[] inQueue = MicetPvPNametagProvider.formatPrefixAndSuffix("\u00a79\u263e", "\u00a7b", inQueueSuffix);
        assertEquals("\u00a79\u263e\u00a7b", inQueue[0]);
        assertEquals("\u00a7b[NoDebuff]", inQueue[1]);

        // Rank suffix appends cleanly after nametag suffix when not in queue
        when(micetPlus.getSuffix()).thenReturn("&7+");
        assertEquals("\u00a7d\u273f\u00a77+", MicetPvPNametagProvider.getAquaCoreSuffix(alice));
    }

    private static Player mockPlayer(String name, boolean hasColorPermission) {
        Player player = mock(Player.class);
        UUID uuid = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getName()).thenReturn(name);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission("aqua.command.color")).thenReturn(hasColorPermission);
        return player;
    }

    private static PlayerData aquaData(Player player, ChatColor color, boolean bold, boolean italic) throws Exception {
        PlayerData data = allocate(PlayerData.class);
        set(data, "uniqueId", player.getUniqueId());
        set(data, "playerName", player.getName());
        data.setNameColor(color);
        data.setNameColorBold(bold);
        data.setNameColorItalic(italic);
        return data;
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
