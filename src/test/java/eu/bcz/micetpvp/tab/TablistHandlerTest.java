package eu.bcz.micetpvp.tab;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.bedfight.BedFightMatchData;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.event.*;
import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.freeze.PlayerFreezeHandler;
import eu.bcz.micetpvp.kittype.*;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.party.*;
import eu.bcz.micetpvp.queue.*;
import eu.revils.revilspvp.kt.uuid.UUIDCache;
import me.activated.core.api.rank.RankData;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.v1_8_R3.CraftServer;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import net.minecraft.server.v1_8_R3.DedicatedPlayerList;
import net.minecraft.server.v1_8_R3.DedicatedServer;
import net.minecraft.server.v1_8_R3.Entity;
import net.minecraft.server.v1_8_R3.EntityPlayer;
import net.minecraft.server.v1_8_R3.AxisAlignedBB;
import net.minecraft.server.v1_8_R3.MovingObjectPosition;
import net.minecraft.server.v1_8_R3.Vec3D;
import net.minecraft.server.v1_8_R3.PlayerList;
import net.minecraft.server.v1_8_R3.MinecraftServer;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.inventory.*;
import org.junit.*;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.util.LegacyComponent;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import eu.bcz.micetpvp.testutil.PacketFixture;
import net.minecraft.server.v1_8_R3.EntityHuman;
import net.minecraft.server.v1_8_R3.EnumDirection;
import net.minecraft.server.v1_8_R3.BlockPosition;
import net.minecraft.server.v1_8_R3.PacketDataSerializer;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.lang.reflect.*;
import java.util.*;
import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TablistHandlerTest {
    private Object previousServer, previousPlugin;
    private MicetPvP plugin;
    private TablistHandler handler;
    private KitType kit;
    private List<KitType> previousKits;
    private final Map<UUID, Player> players = new LinkedHashMap<>();
    private final Map<UUID, Party> parties = new HashMap<>();
    private final Map<Party, PartyMatchQueueEntry> partyQueues = new HashMap<>();
    private final Map<UUID, Match> playing = new HashMap<>(), spectating = new HashMap<>();
    private final Map<UUID, ItemStack[]> inventories = new HashMap<>();
    private final Map<UUID, EntityPlayer> entityPlayers = new HashMap<>();
    private final List<CraftPlayer> onlinePlayers = new ArrayList<>();
    private Player alice, bob, carol;

    private PacketFixture api;

    @Before public void setup() throws Exception {
        api = new PacketFixture();
        net.minecraft.server.v1_8_R3.DispenserRegistry.c();
        previousServer = field(Bukkit.class, "server").get(null);
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        kit = kit();
        previousKits = new ArrayList<>(KitType.getAllTypes());
        KitType.getAllTypes().clear();
        KitType.getAllTypes().add(kit);
        set(kit, "healingMethod", HealingMethod.POTIONS);
        set(kit, "supportsRanked", true);
        set(kit, "defaultInventory", new ItemStack[0]);
        set(kit, "editorItems", new ItemStack[0]);
        CraftServer server = allocate(CraftServer.class);
        DedicatedServer console = allocate(DedicatedServer.class);
        field(MinecraftServer.class, "primaryThread").set(console, Thread.currentThread());
        field(CraftServer.class, "console").set(server, console);
        DedicatedPlayerList playerList = allocate(DedicatedPlayerList.class);
        field(PlayerList.class, "j").set(playerList, entityPlayers);
        field(CraftServer.class, "playerList").set(server, playerList);
        field(CraftServer.class, "playerView").set(server, onlinePlayers);
        field(CraftServer.class, "serverVersion").set(server, "Test server (MC: 1.8.8)");
        field(CraftServer.class, "bukkitVersion").set(server, "1.8.8-R0.1-SNAPSHOT");
        field(CraftServer.class, "pluginManager").set(server, mock(org.bukkit.plugin.PluginManager.class));
        field(Bukkit.class, "server").set(null, server);
        alice = player("Alice"); bob = player("Bob"); carol = player("Carol");
        plugin = allocate(MicetPvP.class);
        field(MicetPvP.class, "instance").set(null, plugin);
        PartyHandler partyHandler = allocate(PartyHandler.class);
        set(partyHandler, "playerPartyCache", parties);
        set(plugin, "partyHandler", partyHandler);
        QueueHandler queueHandler = allocate(QueueHandler.class);
        set(queueHandler, "soloQueueCache", new HashMap<>());
        set(queueHandler, "partyQueueCache", partyQueues);
        set(plugin, "queueHandler", queueHandler);
        FollowHandler followHandler = allocate(FollowHandler.class);
        set(followHandler, "followingData", new HashMap<>());
        set(plugin, "followHandler", followHandler);
        LobbyHandler lobbyHandler = allocate(LobbyHandler.class);
        set(lobbyHandler, "spectatorMode", new HashSet<>());
        set(plugin, "lobbyHandler", lobbyHandler);
        PlayerFreezeHandler freeze = allocate(PlayerFreezeHandler.class);
        set(freeze, "frozenPlayers", new HashMap<>());
        set(plugin, "playerFreezeHandler", freeze);
        EloHandler elo = allocate(EloHandler.class);
        set(elo, "eloData", Collections.singletonMap(Collections.singleton(alice.getUniqueId()),
                Collections.singletonMap(kit, 1337)));
        set(plugin, "eloHandler", elo);
        MatchHandler matches = allocate(MatchHandler.class);
        set(matches, "playingMatchCache", playing);
        set(matches, "spectatingMatchCache", spectating);
        set(plugin, "matchHandler", matches);
        set(plugin, "eventManager", new EventManager(plugin, EventConfig.loadBundledDefault(), System::currentTimeMillis, null));
        set(plugin, "uuidCache", new UUIDCache() {
            @Override public Map<UUID, String> fetchCache() { return Collections.emptyMap(); }
            @Override public void updateCache(UUID uuid, String name) { }
        });
        handler = new TablistHandler(plugin, new TablistSettings(new YamlConfiguration()), p -> 35);
    }

    @After public void cleanup() throws Exception {
        if (api != null) api.close();
        field(Bukkit.class, "server").set(null, previousServer);
        field(MicetPvP.class, "instance").set(null, previousPlugin);
        if (previousKits != null) {
            KitType.getAllTypes().clear();
            KitType.getAllTypes().addAll(previousKits);
        }
        if (plugin != null && plugin.getEventManager() != null) {
            plugin.getEventManager().shutdown();
        }
    }

    @Test public void lobbyDisplaysAllThreeInformationSectionsAndSafeDefaultWithoutRankedKits() throws Exception {
        TabFrame frame = capture(alice, null);
        assertEquals("Your Profile", text(frame, 0, 2));
        assertEquals("Your Elo: 1337", text(frame, 0, 3));
        assertEquals("Ping: 35ms", text(frame, 0, 4));
        assertEquals("", text(frame, 0, 5));
        assertEquals("Online: 24", text(frame, 1, 3));
        assertTrue(frame.text(1, 3).startsWith("\u00a7b\u00a7lOnline"));
        assertEquals("In Queue: 6", text(frame, 1, 4));
        assertEquals("In Fights: 12", text(frame, 1, 5));
        assertEquals("State: Lobby", text(frame, 2, 3));
        assertEquals("", text(frame, 2, 4));
        assertEquals("", text(frame, 2, 5));
        set(kit, "supportsRanked", false);
        assertEquals("Your Elo: " + EloHandler.DEFAULT_ELO, text(capture(alice, null), 0, 3));
    }

    @Test public void partyQueueDisplaysPartyAndQueueInformationAtTheSameTime() throws Exception {
        Party party = allocate(Party.class);
        set(party, "leader", alice.getUniqueId());
        set(party, "members", new LinkedHashSet<>(Arrays.asList(alice.getUniqueId(), bob.getUniqueId())));
        parties.put(alice.getUniqueId(), party); parties.put(bob.getUniqueId(), party);
        MatchQueue queue = allocate(MatchQueue.class);
        set(queue, "kitType", kit); set(queue, "ranked", true);
        PartyMatchQueueEntry entry = allocate(PartyMatchQueueEntry.class);
        field(MatchQueueEntry.class, "queue").set(entry, queue);
        field(MatchQueueEntry.class, "timeJoined").set(entry, java.time.Instant.now());
        partyQueues.put(party, entry);
        TabFrame frame = capture(bob, null);
        assertEquals("State: Queued", text(frame, 2, 3));
        assertEquals("Party: Alice", text(frame, 2, 4));
        assertEquals("Members: 2", text(frame, 2, 5));
        assertEquals("Ranked: Test kit", text(frame, 2, 6));
        assertTrue(text(frame, 2, 7).startsWith("Waiting: "));
        set(handler, "running", true);
        for (Player viewer : players.values()) connect(viewer, 5);
        handler.refresh();
        @SuppressWarnings("unchecked") Map<UUID, TabFrame> frames = (Map<UUID, TabFrame>) field(TablistHandler.class, "frames").get(handler);
        for (TabFrame roster : frames.values()) {
            assertEquals("Alice [Test kit]", text(roster, 0, 9));
            assertEquals("Bob [Test kit]", text(roster, 1, 9));
        }
    }

    @Test public void eliminatedDuelParticipantKeepsOwnSideAndSpectatorsNeverLeakStaffOrBots() throws Exception {
        Match match = duel();
        MatchTeam aliceTeam = match.getTeams().get(0);
        @SuppressWarnings("unchecked") Set<UUID> alive = (Set<UUID>) field(MatchTeam.class, "aliveMembers").get(aliceTeam);
        alive.clear();
        Player staff = player("Staff", "ModMode"), vanished = player("Hidden", "invisible"), bot = player("Robot");
        BotStoragePolicy.quarantine(bot.getUniqueId());
        match.getSpectators().addAll(Arrays.asList(carol.getUniqueId(), staff.getUniqueId(),
                vanished.getUniqueId(), bot.getUniqueId()));
        TabFrame frame = capture(alice, match);
        assertEquals("Alice", text(frame, 0, 2));
        assertEquals("Bob", text(frame, 2, 2));
        assertEquals("\u00a7aAlice", frame.text(0, 2));
        assertEquals("\u00a7cBob", frame.text(2, 2));
        assertEquals("", text(frame, 1, 6));
        assertEquals("Spectators:", text(frame, 0, 7));
        assertEquals("", text(frame, 1, 7));
        assertEquals("Carol", text(frame, 2, 7));
        assertEquals("\u00a77Carol", frame.text(2, 7));
        assertFalse(TablistHandler.isPublic(vanished));
        assertFalse(TablistHandler.isPublic(bot));
        assertTrue(TablistHandler.isPublic(alice));
        match.getSpectators().remove(carol.getUniqueId());
        TabFrame hiddenOnly = capture(alice, match);
        assertEquals("", text(hiddenOnly, 0, 7));
        assertEquals("", text(hiddenOnly, 1, 7));
        assertEquals("", text(hiddenOnly, 2, 7));
    }

    @Test public void twoPersonFfaUsesPersonalAndSituationLayoutAndExternalSpectatorSeesAliveNames() throws Exception {
        Match match = match(MatchKind.PARTY_FFA, team(alice), team(bob));
        TabFrame frame = capture(alice, match);
        assertEquals("FFA", text(frame, 1, 2));
        assertEquals("Players Left: 2/2", text(frame, 2, 3));
        TabFrame watched = capture(carol, match);
        assertEquals("Alive Players", text(watched, 0, 2));
        assertEquals("Alice", text(watched, 0, 4));
        assertEquals("Bob", text(watched, 0, 5));
    }

    @Test public void teamPotionAccuracyIsWeightedAndDeadMembersCannotInflateAverageCps() throws Exception {
        Match match = match(MatchKind.PARTY_TEAM_SPLIT, team(alice, carol), team(bob));
        match.getThrownHp().put(alice.getUniqueId(), 1D);
        match.getThrownHp().put(carol.getUniqueId(), 9D);
        match.getMissedHp().put(alice.getUniqueId(), 1D);
        TabFrame frame = capture(alice, match);
        assertEquals("Team 1", text(frame, 0, 2));
        assertEquals("Left: 2/2", text(frame, 0, 3));
        assertEquals("POT ACC: 90%", text(frame, 0, 4));
        ClickTracker tracker = (ClickTracker) field(TablistHandler.class, "clicks").get(handler);
        for (int i = 0; i < 4; i++) tracker.record(alice.getUniqueId(), 2500);
        for (int i = 0; i < 2; i++) tracker.record(carol.getUniqueId(), 2500);
        assertEquals("Avg CPS: 3.0", text(capture(alice, match), 0, 5));
        @SuppressWarnings("unchecked") Set<UUID> alive = (Set<UUID>) field(MatchTeam.class, "aliveMembers")
                .get(match.getTeams().get(0));
        alive.remove(carol.getUniqueId());
        assertEquals("Avg CPS: 4.0", text(capture(alice, match), 0, 5));
    }

    @Test public void nonPotionModesAndBedRespawningUseModeSpecificStats() throws Exception {
        Match match = duel();
        set(kit, "id", "BOXING");
        match.getTotalHits().put(alice.getUniqueId(), 17);
        assertEquals("Hits: 17/100", text(capture(alice, match), 0, 3));
        set(kit, "id", "Soup"); set(kit, "healingMethod", HealingMethod.SOUP);
        inventories.put(alice.getUniqueId(), new ItemStack[] {new ItemStack(Material.MUSHROOM_SOUP),
                new ItemStack(Material.MUSHROOM_SOUP), new ItemStack(Material.BOWL)});
        assertEquals("Soups Left: 2", text(capture(alice, match), 0, 3));
        set(kit, "healingMethod", HealingMethod.GOLDEN_APPLE);
        inventories.put(alice.getUniqueId(), new ItemStack[] {new ItemStack(Material.GOLDEN_APPLE, 4, (short) 1)});
        assertEquals("Gaps Left: 4", text(capture(alice, match), 0, 3));
        BedFightMatchData bed = allocate(BedFightMatchData.class);
        set(bed, "bedsAlive", Collections.singletonMap(match.getTeams().get(0), true));
        set(bed, "kills", Collections.singletonMap(alice.getUniqueId(), 3));
        set(bed, "respawning", Collections.singleton(alice.getUniqueId()));
        set(match, "bedFightData", bed);
        TabFrame frame = capture(alice, match);
        assertEquals("Bed: Alive", text(frame, 0, 3));
        assertEquals("Kills: 3", text(frame, 0, 4));
        assertEquals("", text(frame, 1, 6));
    }

    @Test public void countdownEndingAndReturnToLobbyReplaceOldMatchInformation() throws Exception {
        Match match = duel();
        set(match, "state", MatchState.COUNTDOWN); set(match, "startedAt", null);
        TabFrame starting = capture(alice, match);
        assertEquals("VS", text(starting, 1, 2));
        assertEquals("State: Starting", text(starting, 1, 3));
        assertEquals("Duration: 00:00", text(starting, 1, 4));
        for (int y = 5; y <= 7; y++) assertEquals("", text(starting, 1, y));
        set(match, "state", MatchState.ENDING);
        set(match, "startedAt", new Date(1000)); set(match, "endedAt", new Date(2000));
        assertEquals("State: Ended", text(capture(alice, match), 1, 3));
        assertEquals("Duration: 00:01", text(capture(alice, match), 1, 4));
        assertEquals("Duration: 00:01", text(handler.capture(alice, match, true, 24, 6, 12, 9000).build(), 1, 4));
        TabFrame lobby = capture(alice, null);
        assertEquals("Server Status", text(lobby, 1, 2));
        assertEquals("", text(lobby, 1, 7));
        handler.refresh();
        assertEquals(Collections.emptyMap(), field(TablistHandler.class, "frames").get(handler));
    }

    @Test public void potionKitShowsNAUntilFirstThrowAndEndingRetainsTheFinalClickWindow() throws Exception {
        set(kit, "defaultInventory", new ItemStack[] {new ItemStack(Material.POTION, 1, (short) 16421)});
        Match match = duel();
        assertEquals("POT ACC: N/A", text(capture(alice, match), 0, 3));
        match.getThrownHp().put(alice.getUniqueId(), 10D);
        match.getMissedHp().put(alice.getUniqueId(), .2D);
        assertEquals("POT ACC: 98%", text(capture(alice, match), 0, 3));
        ClickTracker tracker = (ClickTracker) field(TablistHandler.class, "clicks").get(handler);
        tracker.record(alice.getUniqueId(), 2500);
        tracker.record(alice.getUniqueId(), 2600);
        set(match, "state", MatchState.ENDING);
        assertEquals("CPS: 2", text(capture(alice, match), 0, 4));
        TabFrame later = handler.capture(alice, match, true, 24, 6, 12, 9000).build();
        assertEquals("CPS: 2", text(later, 0, 4));
    }

    @Test public void holdingAttackOnABlockDoesNotCountMiningAnimationsOrLimitAirClicks() throws Exception {
        net.minecraft.server.v1_8_R3.World world = swingWorld(2);
        set(handler, "running", true);
        PlayerAnimationEvent swing = new PlayerAnimationEvent(alice);
        // Cancelled mining/animation must also be filtered, as in protected arenas.
        swing.setCancelled(true);
        for (int i = 0; i < 20; i++) handler.onSwing(swing);
        ClickTracker tracker = (ClickTracker) field(TablistHandler.class, "clicks").get(handler);
        assertEquals(0, tracker.count(alice.getUniqueId(), System.currentTimeMillis()));

        when(world.rayTrace(any(Vec3D.class), any(Vec3D.class), eq(false))).thenReturn(null);
        for (int i = 0; i < 20; i++) handler.onSwing(swing);
        assertEquals(20, tracker.count(alice.getUniqueId(), System.currentTimeMillis()));
        assertEquals("CPS: 20", text(handler.capture(alice, duel(), false, 24, 6, 12,
                System.currentTimeMillis()).build(), 0, 4));
    }

    @Test public void opponentInFrontOfAWallStillCountsCombatSwings() throws Exception {
        net.minecraft.server.v1_8_R3.World world = swingWorld(2.5);
        Entity target = mock(Entity.class);
        when(target.ad()).thenReturn(true);
        when(target.getBoundingBox()).thenReturn(
                new AxisAlignedBB(-0.3, 0, 1.5, 0.3, 1.8, 2.1));
        when(world.getEntities(eq(((TestPlayer) alice).handle),
                any(AxisAlignedBB.class))).thenReturn(Collections.singletonList(target));
        set(handler, "running", true);
        handler.onSwing(new PlayerAnimationEvent(alice));
        ClickTracker tracker = (ClickTracker) field(TablistHandler.class, "clicks").get(handler);
        assertEquals(1, tracker.count(alice.getUniqueId(), System.currentTimeMillis()));

        // An entity behind the block or beside the crosshair cannot turn mining into CPS.
        for (AxisAlignedBB bounds : Arrays.asList(
                new AxisAlignedBB(-0.3, 0, 3, 0.3, 1.8, 3.6),
                new AxisAlignedBB(1, 0, 1.5, 1.6, 1.8, 2.1))) {
            when(target.getBoundingBox()).thenReturn( bounds);
            handler.onSwing(new PlayerAnimationEvent(alice));
        }
        assertEquals(1, tracker.count(alice.getUniqueId(), System.currentTimeMillis()));
    }

    private net.minecraft.server.v1_8_R3.World swingWorld(double blockDistance) {
        net.minecraft.server.v1_8_R3.World world = mock(net.minecraft.server.v1_8_R3.World.class);
        ((TestPlayer) alice).handle.world = world;
        when(world.rayTrace(any(Vec3D.class), any(Vec3D.class), eq(false))).thenReturn(
                new MovingObjectPosition(new Vec3D(0, 1.62, blockDistance), EnumDirection.NORTH, new BlockPosition(0, 1, blockDistance)));
        when(world.getEntities(eq(((TestPlayer) alice).handle),
                any(AxisAlignedBB.class))).thenReturn(Collections.emptyList());
        return world;
    }

    @Test public void botOnlyAppearsInItsMatchAndMixedTeamsLabelTheirBotCount() throws Exception {
        BotStoragePolicy.quarantine(bob.getUniqueId());
        assertFalse(TablistHandler.isPublic(bob));
        Match duel = duel();
        TabFrame frame = capture(alice, duel);
        assertEquals("BOT Bob", text(frame, 2, 2));
        assertEquals("CPS: --", text(frame, 2, 4));
        Match team = match(MatchKind.PARTY_TEAM_SPLIT_WITH_BOT, team(alice), team(bob, carol));
        frame = capture(alice, team);
        assertEquals("Left: 2/2 (1 BOT)", text(frame, 2, 3));
        assertEquals("Avg CPS: 0.0", text(frame, 2, 5));
    }

    @Test public void activeEventIncludesRoleAndCountsAndEndedEventReturnsToLobby() throws Exception {
        EventManager events = plugin.getEventManager();
        EventSession session = new EventSession(1, events, EventType.SUMO, EventScope.PUBLIC,
                alice.getUniqueId(), "Alice", null, EventOptions.builder().build(), new SumoMode());
        session.setState(EventState.RUNNING);
        session.registerParticipantInternal(alice.getUniqueId());
        session.registerParticipantInternal(bob.getUniqueId());
        session.registerSpectatorInternal(carol.getUniqueId(), false);

        TabFrame frame = capture(carol, null);
        assertEquals("Role: Spectating", text(frame, 0, 4));
        assertEquals("Sumo", text(frame, 1, 2));
        assertEquals("Players: 2", text(frame, 2, 3));
        assertEquals("Spectators: 1", text(frame, 2, 4));
        session.setState(EventState.ENDED);
        assertEquals("Server Status", text(capture(carol, null), 1, 2));
    }

    @Test public void lobbyShowsConciseTournamentStatusInLegacyTab() throws Exception {
        EventManager events = plugin.getEventManager();
        TournamentMode mode = new TournamentMode();
        EventSession session = new EventSession(2, events, EventType.TOURNAMENT, EventScope.PUBLIC,
                alice.getUniqueId(), "Alice", null,
                EventOptions.builder().kit(kit).teamSize(1).requiredTeams(8).build(), mode);
        session.setState(EventState.RECRUITING);
        session.registerParticipantInternal(alice.getUniqueId());
        @SuppressWarnings("unchecked")
        List<EventTeam> activeTeams = (List<EventTeam>) field(TournamentMode.class, "activeTeams").get(mode);
        activeTeams.add(new EventTeam(alice.getUniqueId()));

        TabFrame waiting = capture(alice, null);
        assertEquals("State: Tournament", text(waiting, 2, 3));
        assertEquals("Teams: 1/8", text(waiting, 2, 4));

        session.setState(EventState.ENDED);
        assertEquals("State: Lobby", text(capture(alice, null), 2, 3));
    }

    private TabFrame capture(Player viewer, Match match) {
        return handler.capture(viewer, match, false, 24, 6, 12, 3000).build();
    }

    @Test public void legacyGroupsTrackLobbyMatchSpectatorAndReturnWithIndependentNameColors() throws Exception {
        for (int version : new int[] {5}) {
            for (Player player : players.values()) connect(player, version);
            set(handler, "running", true);
            Match match = duel();
            playing.put(alice.getUniqueId(), match); playing.put(bob.getUniqueId(), match);
            handler.refresh();
            TabFrame frame = frames().get(carol.getUniqueId());
            assertEquals("Online: 1", text(frame, 0, 8));
            assertEquals("In Matches: 2", text(frame, 0, 13));
            assertEquals("\u00a7fCarol", frame.text(0, 9));
            assertEquals("\u00a7fAlice", frame.text(0, 14));
            assertEquals("\u00a7fBob", frame.text(1, 14));
            assertEquals("Online: 3", text(frame, 1, 3));
            spectating.put(carol.getUniqueId(), match);
            match.getSpectators().add(carol.getUniqueId());
            handler.refresh();
            frame = frames().get(carol.getUniqueId());
            assertEquals("Online: 0", text(frame, 0, 8));
            assertEquals("In Matches: 3", text(frame, 0, 13));
            assertEquals("\u00a7dAlice", frame.text(0, 2));
            assertEquals("\u00a7bBob", frame.text(2, 2));
            assertEquals("\u00a7fCarol", frame.text(2, 14));
            set(match, "state", MatchState.ENDING);
            handler.refresh();
            assertEquals("In Matches: 3", text(frames().get(carol.getUniqueId()), 0, 13));
            playing.clear(); spectating.clear();
            handler.refresh();
            frame = frames().get(carol.getUniqueId());
            assertEquals("Online: 3", text(frame, 0, 8));
            assertEquals("In Matches: 0", text(frame, 0, 13));
            assertEquals("\u00a7fAlice", frame.text(0, 9));
            assertEquals("\u00a7fCarol", frame.text(2, 9));
            assertEquals("", text(frame, 0, 14));
        }
    }

    @Test public void resolveRankEnforcesWhiteForDefaultAndUsesFullDisplayStyleForSpecialRanks() throws Exception {
        assertTrue(TablistHandler.resolveRank(null).defaultRank);
        assertEquals("\u00a7f", TablistHandler.resolveRank(null).color);

        RankData defaultRank = rank(true, 50, ChatColor.GREEN, true, true);
        TablistHandler.TabRank resolvedDefault = TablistHandler.resolveRank(defaultRank);
        assertTrue(resolvedDefault.defaultRank);
        assertEquals("\u00a7f", resolvedDefault.color);

        TablistHandler.TabRank famous = TablistHandler.resolveRank(rank(false, 200, ChatColor.RED, false, false));
        assertFalse(famous.defaultRank);
        assertEquals(200, famous.weight);
        assertEquals("\u00a7c", famous.color);

        TablistHandler.TabRank media = TablistHandler.resolveRank(rank(false, 150, ChatColor.DARK_PURPLE, false, true));
        assertFalse(media.defaultRank);
        assertEquals(150, media.weight);
        assertEquals("\u00a75\u00a7o", media.color);

        TablistHandler.TabRank owner = TablistHandler.resolveRank(rank(false, 550, ChatColor.DARK_RED, true, true));
        assertFalse(owner.defaultRank);
        assertEquals(550, owner.weight);
        assertEquals("\u00a74\u00a7l\u00a7o", owner.color);

        TablistHandler.TabRank nullColor = TablistHandler.resolveRank(rank(false, 10, null, true, false));
        assertFalse(nullColor.defaultRank);
        assertEquals(10, nullColor.weight);
        assertEquals("\u00a7f\u00a7l", nullColor.color);
    }

    @Test public void legacyRostersSortSpecialRanksBeforeDefaultByWeightAndUseRankColorsForSelfAndOthers() throws Exception {
        Player dave = player("Dave");
        Player erin = player("Erin");
        Map<UUID, TablistHandler.TabRank> rankById = new HashMap<>();
        rankById.put(alice.getUniqueId(), TablistHandler.resolveRank(rank(true, 50, ChatColor.GREEN, false, false)));
        rankById.put(bob.getUniqueId(), TablistHandler.resolveRank(rank(false, 200, ChatColor.RED, false, false)));
        rankById.put(carol.getUniqueId(), TablistHandler.resolveRank(rank(false, 200, ChatColor.DARK_PURPLE, false, true)));
        rankById.put(dave.getUniqueId(), TablistHandler.resolveRank(rank(false, 550, ChatColor.DARK_RED, true, false)));
        rankById.put(erin.getUniqueId(), TablistHandler.resolveRank(rank(false, 10, ChatColor.YELLOW, false, false)));

        handler = new TablistHandler(plugin, new TablistSettings(new YamlConfiguration()), p -> 35,
                p -> rankById.getOrDefault(p.getUniqueId(), TablistHandler.TabRank.DEFAULT));
        set(handler, "running", true);
        for (Player viewer : players.values()) connect(viewer, 5);

        handler.refresh();
        for (Player viewer : Arrays.asList(alice, bob, dave)) {
            TabFrame frame = frames().get(viewer.getUniqueId());
            assertEquals("\u00a74\u00a7lDave", frame.text(0, 9));
            assertEquals("\u00a7cBob", frame.text(1, 9));
            assertEquals("\u00a75\u00a7oCarol", frame.text(2, 9));
            assertEquals("\u00a7eErin", frame.text(0, 10));
            assertEquals("\u00a7fAlice", frame.text(1, 10));
        }

        Match match = match(MatchKind.PARTY_FFA, team(alice), team(bob), team(dave));
        playing.put(alice.getUniqueId(), match);
        playing.put(bob.getUniqueId(), match);
        playing.put(dave.getUniqueId(), match);
        handler.refresh();
        TabFrame frame = frames().get(alice.getUniqueId());
        assertEquals("Online: 2", text(frame, 0, 8));
        assertEquals("\u00a75\u00a7oCarol", frame.text(0, 9));
        assertEquals("\u00a7eErin", frame.text(1, 9));
        assertEquals("In Matches: 3", text(frame, 0, 13));
        assertEquals("\u00a74\u00a7lDave", frame.text(0, 14));
        assertEquals("\u00a7cBob", frame.text(1, 14));
        assertEquals("\u00a7fAlice", frame.text(2, 14));
    }

    @Test public void modernRefreshPopulatesRankDisplayNamesOnlyForVisibleHumansAndSkipsBotsAndHiddenPlayers() throws Exception {
        Player bot = player("BotUser");
        Player hidden = player("VanishedStaff");
        BotStoragePolicy.quarantine(bot.getUniqueId());
        field(CraftPlayer.class, "hiddenPlayers").set(alice, Collections.singleton(hidden.getUniqueId()));
        field(CraftPlayer.class, "entityOnlyHiddenPlayers").set(alice, Collections.singleton(bob.getUniqueId()));

        Map<UUID, TablistHandler.TabRank> rankById = new HashMap<>();
        rankById.put(alice.getUniqueId(), TablistHandler.TabRank.DEFAULT);
        rankById.put(bob.getUniqueId(), TablistHandler.resolveRank(rank(false, 200, ChatColor.RED, false, false)));
        rankById.put(carol.getUniqueId(), TablistHandler.resolveRank(rank(false, 150, ChatColor.DARK_PURPLE, false, true)));
        rankById.put(hidden.getUniqueId(), TablistHandler.resolveRank(rank(false, 400, ChatColor.DARK_RED, true, false)));

        MatchQueue queue = allocate(MatchQueue.class);
        set(queue, "kitType", kit);
        set(queue, "ranked", false);
        SoloMatchQueueEntry queued = allocate(SoloMatchQueueEntry.class);
        field(MatchQueueEntry.class, "queue").set(queued, queue);
        field(MatchQueueEntry.class, "timeJoined").set(queued, java.time.Instant.now());
        set(queued, "player", bob.getUniqueId());
        @SuppressWarnings("unchecked") Map<UUID, SoloMatchQueueEntry> solo =
                (Map<UUID, SoloMatchQueueEntry>) field(QueueHandler.class, "soloQueueCache").get(plugin.getQueueHandler());
        solo.put(bob.getUniqueId(), queued);

        handler = new TablistHandler(plugin, new TablistSettings(new YamlConfiguration()), p -> 35,
                p -> rankById.getOrDefault(p.getUniqueId(), TablistHandler.TabRank.DEFAULT));
        set(handler, "running", true);
        for (Player viewer : players.values()) connect(viewer, 47);

        handler.refresh();
        TabFrame frame = frames().get(alice.getUniqueId());
        for (int x = 0; x < frame.width; x++) for (int y = 0; y < 20; y++) assertEquals("", frame.text(x, y));
        assertEquals(3, frame.modernDisplays.size());
        assertEquals("\u00a7fAlice", frame.modernDisplays.get(alice.getUniqueId()).displayName);
        assertEquals("\u00a7cBob \u00a7b[Test kit]", frame.modernDisplays.get(bob.getUniqueId()).displayName);
        assertEquals("\u00a75\u00a7oCarol", frame.modernDisplays.get(carol.getUniqueId()).displayName);
        assertFalse(frame.modernDisplays.containsKey(bot.getUniqueId()));
        assertFalse(frame.modernDisplays.containsKey(hidden.getUniqueId()));
    }

    @Test public void resolveRankAppliesCustomNameColorWhilePreservingRankOrderAndFallback() throws Exception {
        RankData defaultRank = rank(true, 50, ChatColor.GREEN, false, false);
        TablistHandler.TabRank defaultCustom = TablistHandler.resolveRank(defaultRank, "\u00a7c\u00a7l");
        assertTrue(defaultCustom.defaultRank);
        assertEquals(Integer.MIN_VALUE, defaultCustom.weight);
        assertEquals("\u00a7c\u00a7l", defaultCustom.color);

        RankData vipRank = rank(false, 200, ChatColor.RED, false, false);
        TablistHandler.TabRank vipCustom = TablistHandler.resolveRank(vipRank, "\u00a7b\u00a7o");
        assertFalse(vipCustom.defaultRank);
        assertEquals(200, vipCustom.weight);
        assertEquals("\u00a7b\u00a7o", vipCustom.color);

        TablistHandler.TabRank vipFallbackNull = TablistHandler.resolveRank(vipRank, null);
        assertFalse(vipFallbackNull.defaultRank);
        assertEquals(200, vipFallbackNull.weight);
        assertEquals("\u00a7c", vipFallbackNull.color);

        TablistHandler.TabRank vipFallbackEmpty = TablistHandler.resolveRank(vipRank, "");
        assertEquals("\u00a7c", vipFallbackEmpty.color);

        TablistHandler.TabRank nullRankCustom = TablistHandler.resolveRank(null, "\u00a76");
        assertTrue(nullRankCustom.defaultRank);
        assertEquals("\u00a76", nullRankCustom.color);
    }

    @Test public void legacyMatchUsesCustomColorsOnlyInBottomRostersAndKeepsOpponentPanelControlledByMicetPvP() throws Exception {
        Map<UUID, TablistHandler.TabRank> rankById = new HashMap<>();
        rankById.put(alice.getUniqueId(), TablistHandler.resolveRank(rank(true, 50, ChatColor.GREEN, false, false), "\u00a76\u00a7l"));
        rankById.put(bob.getUniqueId(), TablistHandler.resolveRank(rank(false, 200, ChatColor.RED, false, false), "\u00a7d\u00a7o"));
        rankById.put(carol.getUniqueId(), TablistHandler.resolveRank(rank(false, 400, ChatColor.DARK_RED, false, false), null));

        handler = new TablistHandler(plugin, new TablistSettings(new YamlConfiguration()), p -> 35,
                p -> rankById.getOrDefault(p.getUniqueId(), TablistHandler.TabRank.DEFAULT));
        set(handler, "running", true);
        for (Player viewer : players.values()) connect(viewer, 5);

        Match match = duel();
        playing.put(alice.getUniqueId(), match);
        playing.put(bob.getUniqueId(), match);
        handler.refreshNow();

        TabFrame aliceFrame = frames().get(alice.getUniqueId());
        // Top versus panel remains strictly controlled by MicetPvP / qLib colors.
        assertEquals("\u00a7aAlice", aliceFrame.text(0, 2));
        assertEquals("\u00a7cBob", aliceFrame.text(2, 2));
        // Bottom Online & In Matches rosters use /color while preserving Rank weight sorting.
        assertEquals("Online: 1", text(aliceFrame, 0, 8));
        assertEquals("\u00a74Carol", aliceFrame.text(0, 9));
        assertEquals("In Matches: 2", text(aliceFrame, 0, 13));
        assertEquals("\u00a7d\u00a7oBob", aliceFrame.text(0, 14));
        assertEquals("\u00a76\u00a7lAlice", aliceFrame.text(1, 14));

        // External spectator sees pink/aqua on top versus panel, and custom/rank colors sorted by rank below.
        spectating.put(carol.getUniqueId(), match);
        match.getSpectators().add(carol.getUniqueId());
        handler.refreshNow();

        TabFrame carolFrame = frames().get(carol.getUniqueId());
        assertEquals("\u00a7dAlice", carolFrame.text(0, 2));
        assertEquals("\u00a7bBob", carolFrame.text(2, 2));
        assertEquals("In Matches: 3", text(carolFrame, 0, 13));
        assertEquals("\u00a74Carol", carolFrame.text(0, 14));
        assertEquals("\u00a7d\u00a7oBob", carolFrame.text(1, 14));
        assertEquals("\u00a76\u00a7lAlice", carolFrame.text(2, 14));
    }

    @Test public void modernDisplaysUseCustomNameColorsInBothLobbyAndMatch() throws Exception {
        Map<UUID, TablistHandler.TabRank> rankById = new HashMap<>();
        rankById.put(alice.getUniqueId(), TablistHandler.resolveRank(rank(true, 50, ChatColor.GREEN, false, false), "\u00a76\u00a7l"));
        rankById.put(bob.getUniqueId(), TablistHandler.resolveRank(rank(false, 200, ChatColor.RED, false, false), "\u00a7b\u00a7o"));
        rankById.put(carol.getUniqueId(), TablistHandler.resolveRank(rank(false, 400, ChatColor.DARK_RED, false, false), null));

        handler = new TablistHandler(plugin, new TablistSettings(new YamlConfiguration()), p -> 35,
                p -> rankById.getOrDefault(p.getUniqueId(), TablistHandler.TabRank.DEFAULT));
        set(handler, "running", true);
        for (Player viewer : players.values()) connect(viewer, 47);

        // Lobby state
        handler.refreshNow();
        TabFrame lobbyFrame = frames().get(alice.getUniqueId());
        assertEquals("\u00a76\u00a7lAlice", lobbyFrame.modernDisplays.get(alice.getUniqueId()).displayName);
        assertEquals("\u00a7b\u00a7oBob", lobbyFrame.modernDisplays.get(bob.getUniqueId()).displayName);
        assertEquals("\u00a74Carol", lobbyFrame.modernDisplays.get(carol.getUniqueId()).displayName);

        // Match state (1.8 UPDATE_DISPLAY_NAME remains custom /color independently of ScoreboardTeam above-head colors)
        Match match = duel();
        playing.put(alice.getUniqueId(), match);
        playing.put(bob.getUniqueId(), match);
        handler.refreshNow();
        TabFrame matchFrame = frames().get(alice.getUniqueId());
        assertEquals("\u00a76\u00a7lAlice", matchFrame.modernDisplays.get(alice.getUniqueId()).displayName);
        assertEquals("\u00a7b\u00a7oBob", matchFrame.modernDisplays.get(bob.getUniqueId()).displayName);
        assertEquals("\u00a74Carol", matchFrame.modernDisplays.get(carol.getUniqueId()).displayName);
    }

    private static RankData rank(boolean isDefault, int weight, ChatColor color, boolean bold, boolean italic) throws Exception {
        RankData rank = allocate(RankData.class);
        set(rank, "defaultRank", isDefault);
        set(rank, "weight", weight);
        set(rank, "color", color);
        set(rank, "bold", bold);
        set(rank, "italic", italic);
        return rank;
    }

    @SuppressWarnings("unchecked") private Map<UUID, TabFrame> frames() throws Exception {
        return (Map<UUID, TabFrame>) field(TablistHandler.class, "frames").get(handler);
    }

    @Test public void legacyReceivesGridWhileModernReceivesOnlyExistingHeaderAndFooter() throws Exception {
        for (boolean modern : new boolean[] {false, true}) {
            List<PacketWrapper<?>> sent = new ArrayList<>();
            TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> sent.add(packet));
            TabFrame frame = handler.capture(alice, null, modern, 3, 0, 0, 3000)
                    .roster(Arrays.asList(new TabFrame.Entry("Alice", 35),
                            new TabFrame.Entry("Bob", 45, "&a", "&b[Test kit]")), 0).build();
            packets.update(alice, frame);
            ClientTab client = new ClientTab(modern ? 47 : 5);
            client.accept(sent);
            assertEquals(modern ? 0 : 60, client.names.size());
            if (modern) {
                assertEquals(1, sent.size());
                assertTrue(sent.get(0) instanceof WrapperPlayServerPlayerListHeaderAndFooter);
                assertEquals("Micet REv2", client.header);
                assertTrue(client.footer.contains("1076097032"));
                assertFalse(client.header.contains("Your Profile"));
                assertFalse(client.footer.contains("Your Elo"));
            } else {
                for (int y = 0; y < 20; y++) for (int x = 0; x < frame.width; x++) {
                    assertEquals(ChatColor.stripColor(frame.text(x, y)), client.text(y * 3 + x));
                }
                assertEquals("Your Profile", client.text(6));
                assertEquals("Alice", client.text(27));
                assertEquals("Bob [Test kit]", client.text(28));
                assertTrue(frame.text(0, 9).startsWith("\u00a7f"));
                assertFalse(frame.text(0, 9).contains("\u00a7l"));
                assertEquals("Micet REv2", client.text(1));
                assertEquals("Micet.cc", client.text(57));
                assertEquals("QQ群: 1076097032", client.text(59));
            }
            sent.clear();
            packets.update(alice, frame);
            assertTrue("Unchanged frames must not spam packets", sent.isEmpty());
        }
    }

    @Test public void existingViewerReceivesPlayersWhoJoinLaterAndRemovesPlayersWhoQuit() throws Exception {
        verifyRosterUpdates(5);
    }

    @Test public void modernRefreshOmitsAllPanelAndRosterInformation() throws Exception {
        for (Player player : players.values()) connect(player, 47);
        set(handler, "running", true);
        handler.refresh();
        for (TabFrame frame : frames().values()) {
            assertEquals("Micet REv2", ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', frame.header)));
            assertEquals("Micet.cc     QQ群: 1076097032",
                    ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', frame.footer)));
            for (int x = 0; x < frame.width; x++) for (int y = 0; y < 20; y++) assertEquals("", frame.text(x, y));
        }
    }

    private void verifyRosterUpdates(int version) throws Exception {
        List<PacketWrapper<?>> sent = new ArrayList<>();
        TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> {
            if (viewer == alice) sent.add(packet);
        });
        set(handler, "packets", packets);
        set(handler, "running", true);
        for (Player viewer : players.values()) connect(viewer, version);
        handler.refresh();
        ClientTab client = new ClientTab(version);
        client.accept(sent);
        assertFalse(client.allText().contains("Dave"));
        sent.clear();
        Player dave = player("Dave");
        connect(dave, version);
        handler.refresh();
        client.accept(sent);
        assertTrue(client.allText().contains("Dave"));
        assertTrue(client.allText().contains("Online: 4"));
        sent.clear();
        MatchQueue queue = allocate(MatchQueue.class);
        set(queue, "kitType", kit); set(queue, "ranked", false);
        SoloMatchQueueEntry queued = allocate(SoloMatchQueueEntry.class);
        field(MatchQueueEntry.class, "queue").set(queued, queue);
        field(MatchQueueEntry.class, "timeJoined").set(queued, java.time.Instant.now());
        set(queued, "player", dave.getUniqueId());
        @SuppressWarnings("unchecked") Map<UUID, SoloMatchQueueEntry> solo =
                (Map<UUID, SoloMatchQueueEntry>) field(QueueHandler.class, "soloQueueCache").get(plugin.getQueueHandler());
        solo.put(dave.getUniqueId(), queued);
        handler.refresh();
        client.accept(sent);
        assertTrue(client.allText().contains("Dave [Test kit]"));
        @SuppressWarnings("unchecked") Map<UUID, TabFrame> frames = (Map<UUID, TabFrame>) field(TablistHandler.class, "frames").get(handler);
        for (TabFrame frame : frames.values()) {
            assertEquals("Dave [Test kit]", text(frame, version == 47 ? 3 : 0, version == 47 ? 9 : 10));
        }
        TabFrame own = frames.get(dave.getUniqueId());
        assertEquals("Unranked: Test kit", text(own, 2, 4));
        assertTrue(text(own, 2, 5).startsWith("Waiting: "));
        assertEquals("", text(own, 2, 6));
        sent.clear();
        solo.remove(dave.getUniqueId());
        handler.refresh();
        client.accept(sent);
        assertTrue(client.allText().contains("Dave"));
        assertFalse(client.allText().contains("Dave [Test kit]"));
        sent.clear();
        onlinePlayers.removeIf(viewer -> viewer == dave);
        entityPlayers.remove(dave.getUniqueId());
        packets.forget(dave);
        handler.refresh();
        client.accept(sent);
        assertFalse(client.allText().contains("Dave"));
        assertTrue(client.allText().contains("Online: 3"));
        assertEquals(version == 47 ? 80 : 60, client.names.size());
    }

    @Test public void productionSenderUsesPacketEvents() {
        var packet = TablistPackets.info(new GameProfile(UUID.randomUUID(), "TabCell"), "Custom text", -1, 0);
        TablistPackets.send(alice, packet);
        verify(api.getPlayerManager()).sendPacket(same(alice), same(packet));
    }

    private void login(User user, boolean legacy) {
        var data = new PacketDataSerializer(Unpooled.buffer());
        try {
            data.writeInt(42).writeByte(0).writeByte(0).writeByte(2).writeByte(91);
            data.a("default").writeBoolean(false);
            var event = new PacketFixture.Outbound(user, PacketType.Play.Server.JOIN_GAME, ServerVersion.V_1_8_8, data);
            api.getEventManager().callEvent(event);
            assertFalse(event.isCancelled());
            assertEquals(legacy, event.needsReEncode());
            data.readerIndex(0);
            assertEquals(legacy ? 60 : 91, new WrapperPlayServerJoinGame(event).getMaxPlayers());
        } finally { data.release(); }
    }

    @Test public void loginAdvertisesSixtySlotsEvenBeforeViewerSessionExists() {
        new TablistPackets(plugin);
        for (Player player : new Player[]{null, alice}) {
            for (int version : new int[]{4, 5, 47, 107}) login(PacketFixture.user(player, version), version <= 5);
        }
    }

    private boolean filtered(User user, String name, boolean online) {
        var data = new PacketDataSerializer(Unpooled.buffer());
        try {
            data.a(name).writeBoolean(online).writeShort(35);
            var version = user.getClientVersion().getProtocolVersion() == 4 ? ServerVersion.V_1_7_2 : ServerVersion.V_1_7_10;
            var event = new PacketFixture.Outbound(user, PacketType.Play.Server.PLAYER_INFO, version, data);
            api.getEventManager().callEvent(event, null, true);
            return event.isCancelled();
        } finally { data.release(); }
    }

    @Test public void temporaryPlayerInfoWaitsForRealPlayerBindingBeforeUsingViewerSession() {
        var packets = new TablistPackets(plugin);
        User unknown = PacketFixture.user(null, 5);
        login(unknown, true);
        assertFalse(filtered(unknown, "Bob", true));
        User known = PacketFixture.user(alice, 5);
        login(known, true);
        assertTrue(filtered(known, "Bob", true));
        assertFalse(filtered(PacketFixture.user(bob, 5), "Bob", true));
        packets.forget(alice);
        assertFalse(filtered(known, "Bob", true));
    }

    @Test public void legacyInterceptionLeavesNativeProfilesAndRemovalsAloneAndStopsWhenCleared() {
        var packets = new TablistPackets(plugin);
        for (int protocol : new int[] {4, 5}) {
            User user = PacketFixture.user(alice, protocol);
            assertFalse(filtered(user, "Bob", true));
            packets.update(alice, new TabFrame.Builder(false, new TablistSettings(new YamlConfiguration())).build());
            assertTrue(filtered(user, "Bob", true));
            assertFalse(filtered(user, "Bob", false));
            assertFalse(filtered(user, "§0§0§0§0§0§0§0§r", true));
            var data = Unpooled.buffer();
            try {
                var add = TablistPackets.info(new GameProfile(bob.getUniqueId(), "Bob"), "Bob", 0, 0);
                add.setBuffer(data);
                add.write();
                var nativeEvent = new PacketFixture.Outbound(user, PacketType.Play.Server.PLAYER_INFO, ServerVersion.V_1_8_8, data);
                api.getEventManager().callEvent(nativeEvent);
                assertFalse(nativeEvent.isCancelled());
                assertFalse(nativeEvent.needsReEncode());
            } finally { data.release(); }
            packets.clear(alice);
            assertFalse(filtered(user, "Bob", true));
        }
    }

    @Test public void legacyShutdownRestoresEntityHiddenPlayersButKeepsVanishedPlayersOffTheList() throws Exception {
        field(CraftPlayer.class, "hiddenPlayers").set(alice, Collections.singleton(carol.getUniqueId()));
        field(CraftPlayer.class, "entityOnlyHiddenPlayers").set(alice, Collections.singleton(bob.getUniqueId()));
        assertFalse(alice.canSee(bob));
        assertTrue(((CraftPlayer) alice).canSeeInPlayerList(bob));
        List<PacketWrapper<?>> sent = new ArrayList<>();
        TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> sent.add(packet));
        packets.update(alice, new TabFrame.Builder(false, new TablistSettings(new YamlConfiguration())).build());
        ClientTab client = new ClientTab(5);
        client.accept(sent);
        assertEquals(60, client.names.size());
        sent.clear();
        packets.close();
        client.accept(sent);
        assertEquals(2, client.names.size());
        assertTrue(client.names.containsValue("Alice"));
        assertTrue(client.names.containsValue("Bob"));
        assertFalse(client.names.containsValue("Carol"));
    }

    private void connect(Player player, int version) {
        api.version(player, version);
    }

    private static final class ClientTab {
        final int version;
        final Map<UUID, String> names = new LinkedHashMap<>();
        final Map<UUID, String> displays = new HashMap<>();
        final Map<String, String[]> teams = new HashMap<>();
        final Map<String, String> membership = new HashMap<>();
        String header = "", footer = "";
        ClientTab(int version) { this.version = version; }
        void accept(List<PacketWrapper<?>> packets) {
            for (PacketWrapper<?> packet : packets) {
                PacketFixture.roundTrip(packet);
                if (packet instanceof WrapperPlayServerPlayerInfo info) {
                    for (var row : info.getPlayerDataList()) {
                        var id = row.getUserProfile().getUUID();
                        switch (info.getAction()) {
                            case REMOVE_PLAYER -> { names.remove(id); displays.remove(id); }
                            case ADD_PLAYER -> names.put(id, row.getUserProfile().getName());
                            case UPDATE_DISPLAY_NAME -> displays.put(id, row.getDisplayName() == null ? names.get(id)
                                    : new LegacyComponent(row.getDisplayName()).getLegacy());
                            default -> { }
                        }
                    }
                } else if (packet instanceof WrapperPlayServerTeams team) {
                    String key = team.getTeamName();
                    if (team.getTeamMode() == WrapperPlayServerTeams.TeamMode.REMOVE) {
                        teams.remove(key);
                        membership.values().removeIf(key::equals);
                    }
                    team.getTeamInfo().ifPresent(info -> teams.put(key, new String[]{
                            info.getLegacyPrefix().getLegacy(), info.getLegacySuffix().getLegacy()}));
                    for (String player : team.getPlayers()) membership.put(player, key);
                } else if (packet instanceof WrapperPlayServerPlayerListHeaderAndFooter panel) {
                    header = ChatColor.stripColor(new LegacyComponent(panel.getHeader()).getLegacy());
                    footer = ChatColor.stripColor(new LegacyComponent(panel.getFooter()).getLegacy());
                } else fail("Unexpected packet " + packet);
            }
        }
        String text(int index) {
            UUID id = new ArrayList<>(names.keySet()).get(index);
            if (version >= 20) return ChatColor.stripColor(displays.get(id));
            String name = names.get(id);
            String[] team = teams.get(membership.get(name));
            return ChatColor.stripColor(team == null ? name : team[0] + name + team[1]);
        }
        List<String> allText() {
            List<String> text = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) text.add(text(i));
            return text;
        }
    }

    private Match duel() throws Exception { return match(MatchKind.SOLO_QUEUE, team(alice), team(bob)); }

    @SafeVarargs private final Match match(MatchKind kind, List<UUID>... teams) throws Exception {
        Match match = eu.bcz.micetpvp.testutil.MatchFixtures.match(kit, new MatchContext(kind), false, -1, teams);
        set(match, "state", MatchState.IN_PROGRESS);
        set(match, "spectators", new HashSet<>());
        set(match, "thrownHp", new HashMap<UUID, Double>());
        set(match, "missedHp", new HashMap<UUID, Double>());
        set(match, "totalHits", new HashMap<UUID, Integer>());
        return match;
    }

    private List<UUID> team(Player... players) {
        List<UUID> ids = new ArrayList<>();
        for (Player player : players) ids.add(player.getUniqueId());
        return ids;
    }

    private Player player(String name, String... metadata) throws Exception {
        UUID id = UUID.randomUUID();
        Set<String> flags = new HashSet<>(Arrays.asList(metadata));
        inventories.put(id, new ItemStack[0]);
        PlayerInventory inventory = proxy(PlayerInventory.class, (p, method, args) ->
                method.getName().equals("getContents") ? inventories.get(id) : defaultValue(method.getReturnType()));
        TestPlayer player = allocate(TestPlayer.class);
        player.id = id;
        player.name = name;
        player.inventory = inventory;
        player.flags = flags;
        EntityPlayer entity = allocate(EntityPlayer.class);
        field(Entity.class, "bukkitEntity").set(entity, player);
        field(EntityHuman.class, "bH").set(entity, new GameProfile(id, name));
        field(CraftPlayer.class, "hiddenPlayers").set(player, new HashSet<UUID>());
        field(CraftPlayer.class, "entityOnlyHiddenPlayers").set(player, new HashSet<UUID>());
        player.handle = entity;
        entityPlayers.put(id, entity);
        onlinePlayers.add(player);
        players.put(id, player);
        return player;
    }

    private static String text(TabFrame frame, int x, int y) { return ChatColor.stripColor(frame.text(x, y)); }

    public static class TestPlayer extends CraftPlayer {
        UUID id;
        String name;
        PlayerInventory inventory;
        Set<String> flags;
        EntityPlayer handle;
        public TestPlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return id; }
        @Override public String getName() { return name; }
        @Override public PlayerInventory getInventory() { return inventory; }
        @Override public boolean isOnline() { return true; }
        @Override public boolean hasMetadata(String key) { return flags.contains(key); }
        @Override public EntityPlayer getHandle() { return handle; }
        @Override public Location getEyeLocation() { return new Location(null, 0, 1.62, 0); }
        @Override public GameMode getGameMode() { return GameMode.SURVIVAL; }
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0D;
        if (type == float.class) return 0F;
        return null;
    }
}
