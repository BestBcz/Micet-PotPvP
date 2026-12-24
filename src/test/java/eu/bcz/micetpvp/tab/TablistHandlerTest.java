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
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import net.minecraft.server.v1_7_R4.DedicatedPlayerList;
import net.minecraft.server.v1_7_R4.DedicatedServer;
import net.minecraft.server.v1_7_R4.Entity;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.AxisAlignedBB;
import net.minecraft.server.v1_7_R4.MovingObjectPosition;
import net.minecraft.server.v1_7_R4.Vec3D;
import net.minecraft.server.v1_7_R4.PlayerList;
import net.minecraft.server.v1_7_R4.MinecraftServer;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.inventory.*;
import org.junit.*;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.injector.server.SocketInjector;
import com.comphenix.protocol.injector.server.TemporaryPlayerFactory;
import com.comphenix.protocol.reflect.StructureModifier;
import net.minecraft.server.v1_7_R4.NetworkManager;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketDataSerializer;
import net.minecraft.server.v1_7_R4.PacketPlayOutNamedEntitySpawn;
import net.minecraft.server.v1_7_R4.PacketPlayOutPlayerInfo;
import net.minecraft.server.v1_7_R4.PacketPlayOutScoreboardTeam;
import net.minecraft.server.v1_7_R4.PlayerConnection;
import net.minecraft.server.v1_7_R4.EntityHuman;
import net.minecraft.server.v1_7_R4.ChatSerializer;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import net.minecraft.util.io.netty.buffer.Unpooled;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutRespawn;
import net.minecraft.server.v1_7_R4.PacketPlayOutLogin;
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

    @Before public void setup() throws Exception {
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
        field(PlayerList.class, "uuidMap").set(playerList, entityPlayers);
        field(CraftServer.class, "playerList").set(server, playerList);
        field(CraftServer.class, "playerView").set(server, onlinePlayers);
        field(CraftServer.class, "serverVersion").set(server, "Test server (MC: 1.7.10)");
        field(CraftServer.class, "bukkitVersion").set(server, "1.7.10-R0.1-SNAPSHOT");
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
        net.minecraft.server.v1_7_R4.World world = swingWorld(2);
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
        net.minecraft.server.v1_7_R4.World world = swingWorld(2.5);
        Entity target = mock(Entity.class);
        when(target.R()).thenReturn(true);
        field(Entity.class, "boundingBox").set(target,
                AxisAlignedBB.a(-0.3, 0, 1.5, 0.3, 1.8, 2.1));
        when(world.getEntities(eq(((TestPlayer) alice).handle),
                any(AxisAlignedBB.class))).thenReturn(Collections.singletonList(target));
        set(handler, "running", true);
        handler.onSwing(new PlayerAnimationEvent(alice));
        ClickTracker tracker = (ClickTracker) field(TablistHandler.class, "clicks").get(handler);
        assertEquals(1, tracker.count(alice.getUniqueId(), System.currentTimeMillis()));

        // An entity behind the block or beside the crosshair cannot turn mining into CPS.
        for (AxisAlignedBB bounds : Arrays.asList(
                AxisAlignedBB.a(-0.3, 0, 3, 0.3, 1.8, 3.6),
                AxisAlignedBB.a(1, 0, 1.5, 1.6, 1.8, 2.1))) {
            field(Entity.class, "boundingBox").set(target, bounds);
            handler.onSwing(new PlayerAnimationEvent(alice));
        }
        assertEquals(1, tracker.count(alice.getUniqueId(), System.currentTimeMillis()));
    }

    private net.minecraft.server.v1_7_R4.World swingWorld(double blockDistance) {
        net.minecraft.server.v1_7_R4.World world = mock(net.minecraft.server.v1_7_R4.World.class);
        ((TestPlayer) alice).handle.world = world;
        when(world.rayTrace(any(Vec3D.class), any(Vec3D.class), eq(false))).thenReturn(
                new MovingObjectPosition(0, 1, (int) blockDistance, 2, Vec3D.a(0, 1.62, blockDistance)));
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
            List<Packet> sent = new ArrayList<>();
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
                assertTrue(sent.get(0) instanceof org.spigotmc.ProtocolInjector.PacketTabHeader);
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
        List<Packet> sent = new ArrayList<>();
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

    @Test public void productionSenderProtectsCustomPacketsFromLegacyTabInterceptors() throws Exception {
        Field manager = field(ProtocolLibrary.class, "manager");
        Object previous = manager.get(null);
        ProtocolManager protocol = org.mockito.Mockito.mock(ProtocolManager.class);
        manager.set(null, protocol);
        try {
            GameProfile cell = new GameProfile(UUID.randomUUID(), "TabCell");
            PacketPlayOutPlayerInfo packet = TablistPackets.info(cell, "Custom text", -1, 0);
            TablistPackets.send(alice, packet);
            org.mockito.ArgumentCaptor<PacketContainer> capture = org.mockito.ArgumentCaptor.forClass(PacketContainer.class);
            org.mockito.Mockito.verify(protocol).sendServerPacket(org.mockito.Mockito.same(alice), capture.capture(), org.mockito.Mockito.eq(false));
            assertSame(packet, capture.getValue().getHandle());
            assertEquals(PacketType.Play.Server.PLAYER_INFO, capture.getValue().getType());
        } finally { manager.set(null, previous); }
    }

    @Test public void loginAdvertisesSixtySlotsEvenBeforeViewerSessionExists() throws Exception {
        TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> {});
        connect(alice, 5);
        PacketPlayOutLogin login = new PacketPlayOutLogin();
        field(PacketPlayOutLogin.class, "f").setInt(login, 500);
        packets.onPacketSending(event(alice, login));
        assertEquals(60, field(PacketPlayOutLogin.class, "f").getInt(login));
        connect(alice, 47);
        field(PacketPlayOutLogin.class, "f").setInt(login, 500);
        packets.onPacketSending(event(alice, login));
        assertEquals(500, field(PacketPlayOutLogin.class, "f").getInt(login));
    }

    @Test public void loginUsesConnectionVersionForActualProtocolLibTemporaryPlayers() throws Exception {
        SocketInjector injector = org.mockito.Mockito.mock(SocketInjector.class);
        Player temporary = new TemporaryPlayerFactory().createTemporaryPlayer(Bukkit.getServer(), injector);
        assertFalse(temporary instanceof CraftPlayer);
        try {
            temporary.getUniqueId();
            fail("This pre-login player must not have a UUID yet");
        } catch (UnsupportedOperationException expected) { }
        Field manager = field(ProtocolLibrary.class, "manager");
        Object previous = manager.get(null);
        ProtocolManager protocol = org.mockito.Mockito.mock(ProtocolManager.class);
        manager.set(null, protocol);
        try {
            TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> fail("Login must not create tab entries"));
            for (int version : new int[] {4, 5, 47, -1}) {
                org.mockito.Mockito.when(protocol.getProtocolVersion(temporary)).thenReturn(version);
                for (int originalCapacity : new int[] {60, 500}) {
                    PacketPlayOutLogin login = new PacketPlayOutLogin();
                    field(PacketPlayOutLogin.class, "f").setInt(login, originalCapacity);
                    PacketEvent loginEvent = event(temporary, login);
                    packets.onPacketSending(loginEvent);
                    assertFalse(loginEvent.isCancelled());
                    assertEquals(version == 4 || version == 5 ? 60 : originalCapacity,
                            field(PacketPlayOutLogin.class, "f").getInt(login));
                    assertSame(login, loginEvent.getPacket().getHandle());
                }
            }
            org.mockito.Mockito.verify(protocol, org.mockito.Mockito.times(8)).getProtocolVersion(temporary);
        } finally { manager.set(null, previous); }
    }

    @Test public void temporaryPlayerInfoWaitsForRealPlayerBindingBeforeUsingViewerSession() throws Exception {
        SocketInjector injector = org.mockito.Mockito.mock(SocketInjector.class);
        Player temporary = new TemporaryPlayerFactory().createTemporaryPlayer(Bukkit.getServer(), injector);
        TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> {});
        GameProfile target = new GameProfile(bob.getUniqueId(), "Bob");
        PacketEvent beforeBinding = event(temporary, TablistPackets.info(target, "Bob", 0, 0));
        packets.onPacketSending(beforeBinding);
        assertFalse(beforeBinding.isCancelled());

        org.mockito.Mockito.when(injector.getUpdatedPlayer()).thenReturn(alice);
        packets.update(alice, new TabFrame.Builder(false, new TablistSettings(new YamlConfiguration())).build());
        PacketEvent legacy = event(temporary, TablistPackets.info(target, "Bob", 0, 0));
        packets.onPacketSending(legacy);
        assertTrue("Bound legacy viewers still filter native display entries", legacy.isCancelled());

        packets.clear(alice);
        packets.update(alice, new TabFrame.Builder(true, new TablistSettings(new YamlConfiguration())).build());
        for (int action : new int[] {0, 1, 2, 3, 4}) {
            PacketEvent modern = event(temporary, TablistPackets.info(target, "Bob", 0, action));
            packets.onPacketSending(modern);
            assertFalse("Bound modern viewers must retain all native profile operations", modern.isCancelled());
        }
    }

    @Test public void incompatibleNativePlayerListSettingsPreventTabStartup() throws Exception {
        boolean previousCustom = org.spigotmc.SpigotConfig.onlyCustomTab;
        boolean previousPackets = org.spigotmc.SpigotConfig.playerListPackets;
        org.bukkit.plugin.PluginLogger logger = org.mockito.Mockito.mock(org.bukkit.plugin.PluginLogger.class);
        field(org.bukkit.plugin.java.JavaPlugin.class, "logger").set(plugin, logger);
        try {
            for (boolean customOnly : new boolean[] {true, false}) {
                org.spigotmc.SpigotConfig.onlyCustomTab = customOnly;
                org.spigotmc.SpigotConfig.playerListPackets = customOnly;
                handler.enable();
                assertFalse(field(TablistHandler.class, "running").getBoolean(handler));
                assertNull(field(TablistHandler.class, "packets").get(handler));
                assertTrue(frames().isEmpty());
            }
            org.mockito.Mockito.verify(logger, org.mockito.Mockito.times(2)).severe(
                    org.mockito.Mockito.contains("settings.only-custom-tab: false"));
        } finally {
            org.spigotmc.SpigotConfig.onlyCustomTab = previousCustom;
            org.spigotmc.SpigotConfig.playerListPackets = previousPackets;
        }
    }

    @Test public void legacyInterceptionLeavesEntitySpawnsAndRemovalsAloneAndStopsWhenCleared() throws Exception {
        List<Packet> sent = new ArrayList<>();
        TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> sent.add(packet));
        GameProfile opponent = new GameProfile(bob.getUniqueId(), "Bob");
        PacketEvent vanilla = event(alice, TablistPackets.info(opponent, "Bob", 0, 0));
        packets.onPacketSending(vanilla);
        assertFalse(vanilla.isCancelled());
        packets.update(alice, new TabFrame.Builder(false, new TablistSettings(new YamlConfiguration())).build());
        PacketEvent add = event(alice, TablistPackets.info(opponent, "Bob", 0, 0));
        packets.onPacketSending(add);
        assertTrue(add.isCancelled());
        PacketEvent removal = event(alice, TablistPackets.info(opponent, "Bob", 0, 4));
        packets.onPacketSending(removal);
        assertFalse(removal.isCancelled());
        PacketEvent spawn = event(alice, new PacketPlayOutNamedEntitySpawn());
        packets.onPacketSending(spawn);
        assertFalse(spawn.isCancelled());
        sent.clear();
        packets.clear(alice);
        ClientTab client = new ClientTab(5);
        client.accept(sent);
        assertEquals(0, client.names.size());
        PacketEvent restored = event(alice, TablistPackets.info(opponent, "Bob", 0, 0));
        packets.onPacketSending(restored);
        assertFalse(restored.isCancelled());
    }

    @Test public void legacyShutdownRestoresEntityHiddenPlayersButKeepsVanishedPlayersOffTheList() throws Exception {
        field(CraftPlayer.class, "hiddenPlayers").set(alice, Collections.singleton(carol.getUniqueId()));
        field(CraftPlayer.class, "entityOnlyHiddenPlayers").set(alice, Collections.singleton(bob.getUniqueId()));
        assertFalse(alice.canSee(bob));
        assertTrue(((CraftPlayer) alice).canSeeInPlayerList(bob));
        for (Player player : players.values()) {
            net.minecraft.server.v1_7_R4.PlayerInteractManager interaction = org.mockito.Mockito.mock(
                    net.minecraft.server.v1_7_R4.PlayerInteractManager.class);
            org.mockito.Mockito.when(interaction.getGameMode()).thenReturn(net.minecraft.server.v1_7_R4.EnumGamemode.SURVIVAL);
            field(EntityPlayer.class, "playerInteractManager").set(((TestPlayer) player).handle, interaction);
        }
        List<Packet> sent = new ArrayList<>();
        TablistPackets packets = new TablistPackets(plugin, (viewer, packet) -> sent.add(packet));
        packets.update(alice, new TabFrame.Builder(false, new TablistSettings(new YamlConfiguration())).build());
        ClientTab client = new ClientTab(5);
        client.accept(sent);
        assertEquals(60, client.names.size());
        sent.clear();
        Field manager = field(ProtocolLibrary.class, "manager");
        Object previous = manager.get(null);
        manager.set(null, org.mockito.Mockito.mock(ProtocolManager.class));
        try { packets.close(); }
        finally { manager.set(null, previous); }
        client.accept(sent);
        assertEquals(2, client.names.size());
        assertTrue(client.names.containsValue("Alice"));
        assertTrue(client.names.containsValue("Bob"));
        assertFalse(client.names.containsValue("Carol"));
    }

    private static PacketEvent event(Player viewer, Packet packet) {
        PacketType type = packet instanceof PacketPlayOutPlayerInfo
                ? PacketType.Play.Server.PLAYER_INFO : packet instanceof PacketPlayOutEntityDestroy
                ? PacketType.Play.Server.ENTITY_DESTROY : packet instanceof PacketPlayOutRespawn
                ? PacketType.Play.Server.RESPAWN : packet instanceof PacketPlayOutLogin
                ? PacketType.Play.Server.LOGIN : PacketType.Play.Server.NAMED_ENTITY_SPAWN;
        return PacketEvent.fromServer(viewer, new PacketContainer(type, packet,
                new StructureModifier<Object>(packet.getClass()).withTarget(packet)), viewer);
    }

    private void connect(Player player, int version) throws Exception {
        TestNetwork network = allocate(TestNetwork.class);
        network.version = version;
        PlayerConnection connection = allocate(PlayerConnection.class);
        field(PlayerConnection.class, "networkManager").set(connection, network);
        ((TestPlayer) player).handle.playerConnection = connection;
    }

    public static class TestNetwork extends NetworkManager {
        int version;
        public TestNetwork() { super(false); }
        @Override public int getVersion() { return version; }
    }

    /** Decodes real serialized 1.7/1.8 packets, including legacy team formatting. */
    private static final class ClientTab {
        final int version;
        final Map<UUID, String> names = new LinkedHashMap<>();
        final Map<UUID, String> displays = new HashMap<>();
        final Map<String, String[]> teams = new HashMap<>();
        final Map<String, String> membership = new HashMap<>();
        String header = "", footer = "";
        ClientTab(int version) { this.version = version; }
        void accept(List<Packet> packets) throws Exception {
            for (Packet packet : packets) {
                PacketDataSerializer wire = new PacketDataSerializer(Unpooled.buffer(), version);
                try {
                    packet.b(wire);
                    if (packet instanceof PacketPlayOutPlayerInfo) {
                        if (version < 20) {
                            String name = wire.c(16);
                            UUID id = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            if (wire.readBoolean()) names.put(id, name); else names.remove(id);
                            wire.readShort();
                        } else {
                            int action = wire.a();
                            assertEquals(1, wire.a());
                            UUID id = new UUID(wire.readLong(), wire.readLong());
                            if (action == 0) {
                                String name = wire.c(16);
                                names.put(id, name);
                                int properties = wire.a();
                                for (int i = 0; i < properties; i++) {
                                    wire.c(32767); wire.c(32767);
                                    if (wire.readBoolean()) wire.c(32767);
                                }
                                wire.a(); wire.a();
                                displays.put(id, wire.readBoolean() ? ChatSerializer.a(wire.c(32767)).c() : name);
                            } else if (action == 3) {
                                String display = wire.readBoolean() ? ChatSerializer.a(wire.c(32767)).c() : names.get(id);
                                if (names.containsKey(id)) displays.put(id, display);
                            } else if (action == 2) wire.a();
                            else if (action == 4) { names.remove(id); displays.remove(id); }
                        }
                    } else if (packet instanceof PacketPlayOutScoreboardTeam) {
                        String name = wire.c(16);
                        int mode = wire.readByte();
                        if (mode == 0 || mode == 2) {
                            wire.c(16);
                            teams.put(name, new String[] {wire.c(16), wire.c(16)});
                            wire.readByte();
                        }
                        if (mode == 0) {
                            int count = version < 16 ? wire.readShort() : wire.a();
                            for (int i = 0; i < count; i++) membership.put(wire.c(16), name);
                        } else if (mode == 1) teams.remove(name);
                    } else {
                        header = ChatColor.stripColor(ChatSerializer.a(wire.c(32767)).c());
                        footer = ChatColor.stripColor(ChatSerializer.a(wire.c(32767)).c());
                    }
                    assertEquals("Unparsed bytes for " + packet.getClass(), 0, wire.readableBytes());
                } finally { wire.release(); }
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
        field(EntityHuman.class, "i").set(entity, new GameProfile(id, name));
        entity.listName = name;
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
