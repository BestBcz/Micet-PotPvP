package eu.bcz.micetpvp.nomisplace;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.MongoDatabase;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.queue.*;
import eu.revils.revilspvp.kt.menu.Button;
import net.hylist.profile.CraftKnockbackProfile;
import net.hylist.profile.KnockbackProfile;
import net.hylist.profile.ProfileManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.spigotmc.SpigotConfig;
import sun.misc.Unsafe;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class NoMisplaceQueueTest {
    private Object previousServer, previousPlugin;
    private KitType kit;
    private QueueHandler queues;
    private final Table<KitType, Boolean, MatchQueue> solo = HashBasedTable.create();
    private final Table<KitType, Boolean, MatchQueue> party = HashBasedTable.create();
    private final Set<Match> matches = new HashSet<>();
    private final KbSelection mine = KbSelection.preset(KbSelection.MINEHQ);
    private final KbSelection syuu = KbSelection.preset(KbSelection.SYUU);

    @Before public void setup() throws Exception {
        previousServer = field(Bukkit.class, "server").get(null);
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        field(Bukkit.class, "server").set(null, allocate(CraftServer.class));
        MicetPvP plugin = allocate(MicetPvP.class);
        Object cursor = proxy(MongoCursor.class, false);
        Object iterable = proxy(FindIterable.class, cursor);
        Object collection = proxy(MongoCollection.class, iterable);
        field(MicetPvP.class, "mongoDatabase").set(plugin, proxy(MongoDatabase.class, collection));
        field(MicetPvP.class, "instance").set(null, plugin);
        kit = new KitType("NoMisPlace");
        queues = allocate(QueueHandler.class);
        field(QueueHandler.class, "soloQueues").set(queues, solo);
        field(QueueHandler.class, "partyQueues").set(queues, party);
        MatchHandler handler = allocate(MatchHandler.class);
        field(MatchHandler.class, "hostedMatches").set(handler, matches);
        field(MicetPvP.class, "matchHandler").set(plugin, handler);
        field(MicetPvP.class, "queueHandler").set(plugin, queues);
    }

    @After public void cleanup() throws Exception {
        field(Bukkit.class, "server").set(null, previousServer);
        field(MicetPvP.class, "instance").set(null, previousPlugin);
    }

    @Test public void stacksShowActivityAndClampWithoutLosingExactCounts() {
        int[][] cases = {{0, 0, 1}, {1, 0, 2}, {0, 2, 2}, {1, 2, 3},
                {0, 4, 4}, {30, 50, 64}, {0, 1, 1}};
        for (int[] example : cases) {
            KbQueuePopulation population = new KbQueuePopulation(example[0], example[1]);
            assertEquals(example[2], population.getStackSize());
            assertEquals(example[0], population.getQueued());
            assertEquals(example[1], population.getFighting());
        }
    }

    @Test public void populationSeparatesPoolsKitsRankedStatusAndProfiles() throws Exception {
        addQueued(kit, false, false, mine, 2);
        addQueued(kit, false, false, syuu, 1);
        addQueued(kit, false, true, mine, 4);
        addQueued(kit, true, false, mine, 1);
        KitType otherKit = new KitType("Other");
        addQueued(otherKit, false, false, mine, 1);
        addMatch(kit, MatchKind.SOLO_QUEUE, false, mine, MatchState.COUNTDOWN, 2);
        Match ongoing = addMatch(kit, MatchKind.SOLO_QUEUE, false, mine, MatchState.IN_PROGRESS, 2);
        Set<?> alive = (Set<?>) field(MatchTeam.class, "aliveMembers").get(ongoing.getTeams().get(0));
        alive.remove(alive.iterator().next()); // Eliminated players and spectators are not fighting.
        addMatch(kit, MatchKind.PARTY_QUEUE, false, mine, MatchState.IN_PROGRESS, 4);
        addMatch(kit, MatchKind.SOLO_QUEUE, true, mine, MatchState.IN_PROGRESS, 2);
        addMatch(otherKit, MatchKind.SOLO_QUEUE, false, mine, MatchState.IN_PROGRESS, 2);
        addMatch(kit, MatchKind.SOLO_QUEUE, false, syuu, MatchState.IN_PROGRESS, 2);
        addMatch(kit, MatchKind.SOLO_QUEUE, false, mine, MatchState.ENDING, 2);
        addMatch(kit, MatchKind.SOLO_QUEUE, false, mine, MatchState.TERMINATED, 2);
        for (MatchKind kind : MatchKind.values()) {
            if (kind != MatchKind.SOLO_QUEUE && kind != MatchKind.PARTY_QUEUE)
                addMatch(kit, kind, false, mine, MatchState.IN_PROGRESS, 2);
        }
        assertPopulation(kit, false, false, mine, 2, 3);
        assertPopulation(kit, false, true, mine, 4, 4);
        assertPopulation(kit, true, false, mine, 1, 2);
        assertPopulation(otherKit, false, false, mine, 1, 2);
        assertPopulation(kit, false, false, syuu, 1, 2);

        field(Match.class, "state").set(ongoing, MatchState.ENDING);
        entries(solo.get(kit, false)).remove(0);
        assertPopulation(kit, false, false, mine, 1, 2);
        assertPopulation(kit, false, false, KbSelection.preset(KbSelection.MMC), 0, 0);
    }

    @Test public void queueMenuRefreshesCountsWhilePrivateMenuKeepsCustom() throws Exception {
        Map<KbSelection, KbQueuePopulation> populations = new HashMap<>();
        populations.put(mine, new KbQueuePopulation(1, 0));
        AtomicInteger selected = new AtomicInteger();
        SelectKbMenu menu = new SelectKbMenu(kb -> selected.incrementAndGet(),
                kb -> populations.getOrDefault(kb, new KbQueuePopulation(0, 0)));
        Map<Integer, Button> buttons = menu.getButtons(null);
        assertEquals(new HashSet<>(Arrays.asList(2, 4, 6)), buttons.keySet());
        assertEquals(9, menu.size(buttons));
        assertTrue(menu.getPlaceholder());
        assertTrue(menu.getAutoUpdate());
        assertEquals(Material.PAPER, buttons.get(2).getMaterial(null));
        assertEquals(2, buttons.get(2).getAmount(null));
        assertEquals("正在排队人数: 1", ChatColor.stripColor(buttons.get(2).getDescription(null).get(2)));

        populations.put(mine, new KbQueuePopulation(1, 2));
        buttons = menu.getButtons(null); // Same refresh path used by Menu's existing task.
        assertEquals(3, buttons.get(2).getAmount(null));
        assertEquals("正在对战人数: 2", ChatColor.stripColor(buttons.get(2).getDescription(null).get(1)));
        menu.onClose(allocate(TestPlayer.class), true);
        assertEquals(0, selected.get());

        SelectKbMenu privateMenu = new SelectKbMenu(kb -> selected.incrementAndGet());
        assertEquals(new HashSet<>(Arrays.asList(1, 3, 5, 7)), privateMenu.getButtons(null).keySet());
        assertEquals("自定义击退", ChatColor.stripColor(privateMenu.getButtons(null).get(7).getName(null)));
    }

    @Test public void mmcButtonsSelectTheMmcProfile() {
        KnockbackProfile mmc = new CraftKnockbackProfile("MMC");
        @SuppressWarnings("unchecked")
        ProfileManager<KnockbackProfile> manager = mock(ProfileManager.class);
        when(manager.getProfileByName("MMC")).thenReturn(mmc);

        ProfileManager<KnockbackProfile> previous = SpigotConfig.knockbackManager;
        SpigotConfig.knockbackManager = manager;
        try {
            Player player = mock(Player.class);
            List<KnockbackProfile> selected = new ArrayList<>();
            SelectKbMenu queueMenu = new SelectKbMenu(kb -> selected.add(kb.resolve()),
                    kb -> new KbQueuePopulation(0, 0));
            SelectKbMenu privateMenu = new SelectKbMenu(kb -> selected.add(kb.resolve()));

            Button queueButton = queueMenu.getButtons(player).get(6);
            Button privateButton = privateMenu.getButtons(player).get(5);
            assertEquals("MMC", ChatColor.stripColor(queueButton.getName(player)));
            assertEquals("MMC", ChatColor.stripColor(privateButton.getName(player)));
            queueButton.clicked(player, 6, ClickType.LEFT, null);
            privateButton.clicked(player, 5, ClickType.LEFT, null);
            assertEquals(Arrays.asList(mmc, mmc), selected);
        } finally {
            SpigotConfig.knockbackManager = previous;
        }
    }

    @Test public void customCannotEnterQueueButItsPrivateMatchSnapshotSurvives() throws Exception {
        KbSelection custom = KbSelection.customFromBase(new CraftKnockbackProfile("default"), -0.1, 0.2, 0.3);
        List<String> messages = new ArrayList<>();
        TestPlayer player = allocate(TestPlayer.class);
        player.messages = messages;
        assertFalse(queues.joinQueue(player, kit, false, custom));
        assertTrue(messages.get(0).contains("自定义 KB"));
        assertFalse(NoMisplaceKb.validateQueue(kit, custom, null));
        assertTrue(NoMisplaceKb.validate(kit, custom, null));
        MatchContext context = new MatchContext(MatchKind.BOT_DUEL).withKbSelection(custom)
                .withMapRange(Collections.singleton("Arena"));
        assertSame(custom, context.getKbSelection());
        assertTrue(context.isBotMatch());
        for (MatchKind kind : Arrays.asList(MatchKind.SOLO_QUEUE, MatchKind.PARTY_QUEUE)) {
            MatchContext queueContext = new MatchContext(kind).withKbSelection(mine)
                    .withMapRange(Collections.singleton("Arena"));
            assertEquals(kind, queueContext.getKind());
            assertSame(mine, queueContext.getKbSelection());
            assertFalse(queueContext.isBotMatch());
            assertFalse(queueContext.isPartyReplayable());
        }
    }

    private void assertPopulation(KitType type, boolean ranked, boolean isParty, KbSelection kb, int queued, int fighting) {
        KbQueuePopulation population = queues.getKbPopulation(type, ranked, isParty, kb);
        assertEquals(queued, population.getQueued());
        assertEquals(fighting, population.getFighting());
    }

    private void addQueued(KitType type, boolean ranked, boolean isParty, KbSelection kb, int count) throws Exception {
        Table<KitType, Boolean, MatchQueue> table = isParty ? party : solo;
        MatchQueue queue = table.get(type, ranked);
        if (queue == null) {
            Constructor<MatchQueue> constructor = MatchQueue.class.getDeclaredConstructor(KitType.class, boolean.class);
            constructor.setAccessible(true);
            queue = constructor.newInstance(type, ranked);
            table.put(type, ranked, queue);
        }
        if (isParty) {
            Party group = allocate(Party.class);
            Set<UUID> members = new HashSet<>();
            for (int i = 0; i < count; i++) members.add(UUID.randomUUID());
            field(Party.class, "members").set(group, members);
            PartyMatchQueueEntry entry = allocate(PartyMatchQueueEntry.class);
            field(PartyMatchQueueEntry.class, "party").set(entry, group);
            field(MatchQueueEntry.class, "kbSelection").set(entry, kb);
            entries(queue).add(entry);
        } else {
            for (int i = 0; i < count; i++) {
                SoloMatchQueueEntry entry = allocate(SoloMatchQueueEntry.class);
                field(SoloMatchQueueEntry.class, "player").set(entry, UUID.randomUUID());
                field(MatchQueueEntry.class, "kbSelection").set(entry, kb);
                entries(queue).add(entry);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private List<MatchQueueEntry> entries(MatchQueue queue) throws Exception {
        return (List<MatchQueueEntry>) field(MatchQueue.class, "entries").get(queue);
    }

    private Match addMatch(KitType type, MatchKind kind, boolean ranked, KbSelection kb,
            MatchState state, int players) throws Exception {
        Match match = allocate(Match.class);
        field(Match.class, "kitType").set(match, type);
        field(Match.class, "ranked").set(match, ranked);
        field(Match.class, "state").set(match, state);
        field(Match.class, "context").set(match, new MatchContext(kind).withKbSelection(kb));
        List<UUID> members = new ArrayList<>();
        for (int i = 0; i < players; i++) members.add(UUID.randomUUID());
        field(Match.class, "teams").set(match, Collections.singletonList(new MatchTeam(members)));
        matches.add(match);
        return match;
    }

    private static Object proxy(Class<?> type, Object result) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, method, args) -> result);
    }

    public static class TestPlayer extends CraftPlayer {
        private List<String> messages;
        public TestPlayer() { super(null, null); }
        @Override public boolean isOnline() { return true; }
        @Override public void sendMessage(String message) { messages.add(message); }
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        return type.cast(((Unsafe) field(Unsafe.class, "theUnsafe").get(null)).allocateInstance(type));
    }
}
