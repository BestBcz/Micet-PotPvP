package eu.bcz.micetpvp.tab;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import com.qrakn.morpheus.game.GameState;
import com.qrakn.morpheus.game.event.GameEvent;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.bedfight.BedFightMatchData;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.freeze.PlayerFreezeHandler;
import eu.bcz.micetpvp.kittype.*;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.party.*;
import eu.bcz.micetpvp.queue.*;
import eu.revils.revilspvp.kt.uuid.UUIDCache;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import net.minecraft.server.v1_7_R4.DedicatedPlayerList;
import net.minecraft.server.v1_7_R4.DedicatedServer;
import net.minecraft.server.v1_7_R4.Entity;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.PlayerList;
import net.minecraft.server.v1_7_R4.MinecraftServer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.junit.*;
import java.lang.reflect.*;
import java.util.*;
import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;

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
        @SuppressWarnings("unchecked") List<Game> games = (List<Game>) field(GameQueue.class, "runningGames").get(GameQueue.INSTANCE);
        games.removeIf(game -> game.getHost() == alice);
    }

    @Test public void lobbyDisplaysAllThreeInformationSectionsAndSafeDefaultWithoutRankedKits() throws Exception {
        TabFrame frame = capture(alice, null);
        assertEquals("Your Profile", text(frame, 0, 2));
        assertEquals("Your Elo: 1337", text(frame, 0, 4));
        assertEquals("Ping: 35ms", text(frame, 0, 5));
        assertEquals("Online: 24", text(frame, 1, 3));
        assertTrue(frame.text(1, 3).startsWith("\u00a7b\u00a7lOnline"));
        assertEquals("In Queue: 6", text(frame, 1, 4));
        assertEquals("In Fights: 12", text(frame, 1, 5));
        assertEquals("State: Lobby", text(frame, 2, 3));
        assertEquals("Party: Solo", text(frame, 2, 4));
        set(kit, "supportsRanked", false);
        assertEquals("Your Elo: " + EloHandler.DEFAULT_ELO, text(capture(alice, null), 0, 4));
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
        assertEquals("You: Eliminated", text(frame, 1, 6));
        assertEquals("Spectators:", text(frame, 0, 7));
        assertEquals("Carol", text(frame, 1, 7));
        assertEquals("", text(frame, 2, 7));
        assertFalse(TablistHandler.isPublic(vanished));
        assertFalse(TablistHandler.isPublic(bot));
        assertTrue(TablistHandler.isPublic(alice));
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
        assertEquals("Potion Accuracy: 90%", text(frame, 0, 4));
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
        assertEquals("You: Respawning", text(frame, 1, 6));
    }

    @Test public void countdownEndingAndReturnToLobbyReplaceOldMatchInformation() throws Exception {
        Match match = duel();
        set(match, "state", MatchState.COUNTDOWN); set(match, "startedAt", null);
        assertEquals("State: Starting", text(capture(alice, match), 1, 4));
        assertEquals("", text(capture(alice, match), 1, 6));
        assertEquals("Duration: 00:00", text(capture(alice, match), 1, 5));
        set(match, "state", MatchState.ENDING);
        set(match, "startedAt", new Date(1000)); set(match, "endedAt", new Date(2000));
        assertEquals("State: Ended", text(capture(alice, match), 1, 4));
        assertEquals("", text(capture(alice, match), 1, 6));
        assertEquals("Duration: 00:01", text(capture(alice, match), 1, 5));
        TabFrame lobby = capture(alice, null);
        assertEquals("Server Status", text(lobby, 1, 2));
        assertEquals("", text(lobby, 1, 7));
        assertNull(handler.provide(alice));
    }

    @Test public void potionKitShowsNAUntilFirstThrowAndEndingRetainsTheFinalClickWindow() throws Exception {
        set(kit, "defaultInventory", new ItemStack[] {new ItemStack(Material.POTION, 1, (short) 16421)});
        Match match = duel();
        assertEquals("Potion Accuracy: N/A", text(capture(alice, match), 0, 3));
        match.getThrownHp().put(alice.getUniqueId(), 10D);
        match.getMissedHp().put(alice.getUniqueId(), .2D);
        assertEquals("Potion Accuracy: 98%", text(capture(alice, match), 0, 3));
        ClickTracker tracker = (ClickTracker) field(TablistHandler.class, "clicks").get(handler);
        tracker.record(alice.getUniqueId(), 2500);
        tracker.record(alice.getUniqueId(), 2600);
        set(match, "state", MatchState.ENDING);
        assertEquals("CPS: 2", text(capture(alice, match), 0, 4));
        TabFrame later = handler.capture(alice, match, true, 24, 6, 12, 9000).build();
        assertEquals("CPS: 2", text(later, 0, 4));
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
        Game game = allocate(Game.class);
        set(game, "event", proxy(GameEvent.class, (p, method, args) -> method.getName().equals("getName") ? "Sumo" : null));
        set(game, "host", alice); set(game, "state", GameState.RUNNING);
        set(game, "players", new HashSet<>(Arrays.asList(alice, bob, carol)));
        set(game, "spectators", new HashSet<>(Collections.singleton(carol)));
        @SuppressWarnings("unchecked") List<Game> games = (List<Game>) field(GameQueue.class, "runningGames").get(GameQueue.INSTANCE);
        games.add(game);
        TabFrame frame = capture(carol, null);
        assertEquals("Role: Spectating", text(frame, 0, 5));
        assertEquals("Sumo", text(frame, 1, 2));
        assertEquals("Players: 2", text(frame, 2, 3));
        assertEquals("Spectators: 1", text(frame, 2, 4));
        set(game, "state", GameState.ENDED);
        assertEquals("Server Status", text(capture(carol, null), 1, 2));
    }

    private TabFrame capture(Player viewer, Match match) {
        return handler.capture(viewer, match, false, 24, 6, 12, 3000).build();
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
