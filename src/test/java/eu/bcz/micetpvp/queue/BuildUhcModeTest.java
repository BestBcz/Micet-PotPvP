package eu.bcz.micetpvp.queue;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import com.mongodb.client.*;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.PendingBotDuel;
import eu.bcz.micetpvp.Micet.listener.MatchRequeueListener;
import eu.bcz.micetpvp.builduhc.*;
import eu.bcz.micetpvp.duel.DuelInvite;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.listener.BowHealthListener;
import eu.bcz.micetpvp.listener.BasicPreventionListener;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.listener.MatchGeneralListener;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.replay.PartyReplayData;
import eu.bcz.micetpvp.queue.command.QueueJoinClickCommand;
import eu.bcz.micetpvp.queue.listener.QueueInviteListener;
import eu.bcz.micetpvp.event.EventOptions;
import eu.bcz.micetpvp.rematch.RematchData;
import eu.bcz.micetpvp.rematch.RematchHandler;
import eu.revils.revilspvp.kt.menu.Button;
import net.md_5.bungee.api.chat.BaseComponent;
import org.bukkit.*;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftArrow;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_7_R4.scheduler.CraftScheduler;
import org.bukkit.entity.Player;
import org.bukkit.entity.Arrow;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.projectiles.ProjectileSource;
import org.junit.*;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class BuildUhcModeTest {
    private Object previousServer, previousPlugin;
    private CraftServer server;
    private MicetPvP plugin;
    private KitType kit;
    private QueueHandler queues;
    private MatchHandler matchHandler;
    private final Table<KitType, Boolean, MatchQueue> solo = HashBasedTable.create();
    private final Table<KitType, Boolean, MatchQueue> party = HashBasedTable.create();
    private final Set<Match> matches = new HashSet<>();
    private final Map<UUID, Match> playing = new HashMap<>();
    private final Map<UUID, SoloMatchQueueEntry> queued = new HashMap<>();

    @Before public void setup() throws Exception {
        previousServer = field(Bukkit.class, "server").get(null);
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        server = allocate(CraftServer.class);
        field(CraftServer.class, "playerView").set(server, Collections.emptyList());
        field(Bukkit.class, "server").set(null, server);
        plugin = allocate(MicetPvP.class);
        Object cursor = proxy(MongoCursor.class, false);
        Object iterable = proxy(FindIterable.class, cursor);
        Object collection = proxy(MongoCollection.class, iterable);
        field(MicetPvP.class, "mongoDatabase").set(plugin, proxy(MongoDatabase.class, collection));
        field(MicetPvP.class, "instance").set(null, plugin);
        kit = new KitType("BuildUHC");
        KitType.getAllTypes().add(kit);
        queues = allocate(QueueHandler.class);
        field(QueueHandler.class, "soloQueues").set(queues, solo);
        field(QueueHandler.class, "partyQueues").set(queues, party);
        field(QueueHandler.class, "soloQueueCache").set(queues, queued);
        matchHandler = allocate(MatchHandler.class);
        field(MatchHandler.class, "hostedMatches").set(matchHandler, matches);
        field(MatchHandler.class, "playingMatchCache").set(matchHandler, playing);
        field(MicetPvP.class, "matchHandler").set(plugin, matchHandler);
        field(MicetPvP.class, "queueHandler").set(plugin, queues);
    }

    @After public void cleanup() throws Exception {
        if (kit != null) KitType.getAllTypes().remove(kit);
        field(Bukkit.class, "server").set(null, previousServer);
        field(MicetPvP.class, "instance").set(null, previousPlugin);
    }

    @Test public void selfArrowExceptionKeepsDamageCancellationAndOpponentAttribution() throws Exception {
        TestPlayer player = player();
        TestPlayer opponent = player();
        Match match = match(kit, MatchKind.SOLO_QUEUE, false, BuildUhcMode.BOWBOOST,
                MatchState.IN_PROGRESS, player, opponent);
        @SuppressWarnings("unchecked") Map<UUID, UUID> lastDamagers = (Map<UUID, UUID>) field(Match.class, "lastDamagers").get(match);
        lastDamagers.put(player.id, opponent.id);
        EntityDamageByEntityEvent event = arrowDamage(player, player);
        new MatchGeneralListener().onEntityDamageByEntity(event);
        assertFalse(event.isCancelled());
        assertEquals(3.0, event.getDamage(), 0.0);
        assertEquals(opponent.id, lastDamagers.get(player.id));
        event.setCancelled(true);
        new MatchGeneralListener().onEntityDamageByEntity(event);
        assertTrue(event.isCancelled());
        // A self hit must not schedule an opponent-health notification.
        new BowHealthListener().onEntityDamageByEntity(arrowDamage(player, player));
        assertTrue(player.messages.isEmpty());
        EntityDamageByEntityEvent enemyHit = arrowDamage(opponent, player);
        new MatchGeneralListener().onEntityDamageByEntity(enemyHit);
        assertFalse(enemyHit.isCancelled());
        EntityDamageByEntityEvent meleeSelfHit = new EntityDamageByEntityEvent(player, player, DamageCause.ENTITY_ATTACK, 3.0);
        new MatchGeneralListener().onEntityDamageByEntity(meleeSelfHit);
        assertTrue(meleeSelfHit.isCancelled());
    }

    @Test public void normalModeOtherKitsDeadPlayersAndInactiveMatchesCannotSelfShoot() throws Exception {
        TestPlayer player = player();
        Match match = match(kit, MatchKind.SOLO_QUEUE, false, BuildUhcMode.NORMAL,
                MatchState.IN_PROGRESS, player);
        assertSelfHitCancelled(player);
        field(Match.class, "context").set(match, match.getContext().withBuildUhcMode(BuildUhcMode.BOWBOOST));
        for (MatchState state : MatchState.values()) {
            if (state == MatchState.IN_PROGRESS) continue;
            field(Match.class, "state").set(match, state);
            assertSelfHitCancelled(player);
        }
        field(Match.class, "state").set(match, MatchState.IN_PROGRESS);
        field(Match.class, "kitType").set(match, new KitType("NoDebuff"));
        assertSelfHitCancelled(player);
        field(Match.class, "kitType").set(match, kit);
        field(Match.class, "teams").set(match, Collections.singletonList(new MatchTeam(Collections.emptySet())));
        assertSelfHitCancelled(player);
        playing.remove(player.id);
        assertSelfHitCancelled(player);
    }

    @Test public void bowboostDoesNotAllowArrowsToDamageTeammates() throws Exception {
        TestPlayer a = player(), b = player();
        Match match = match(kit, MatchKind.PARTY_QUEUE, false, BuildUhcMode.BOWBOOST,
                MatchState.IN_PROGRESS, a, b);
        field(Match.class, "teams").set(match, Collections.singletonList(new MatchTeam(Arrays.asList(a.id, b.id))));
        EntityDamageByEntityEvent hit = arrowDamage(a, b);
        new MatchGeneralListener().onEntityDamageByEntity(hit);
        assertTrue(hit.isCancelled());
    }

    @Test public void matchmakingSkipsDifferentModesAndRetainsRankedEloWindow() throws Exception {
        MatchQueue queue = new MatchQueue(kit, false);
        SoloMatchQueueEntry normal = entry(queue, BuildUhcMode.NORMAL);
        SoloMatchQueueEntry boost = entry(queue, BuildUhcMode.BOWBOOST);
        SoloMatchQueueEntry anotherNormal = entry(queue, BuildUhcMode.NORMAL);
        assertEquals(1, queue.findPartner(normal, Arrays.asList(boost, anotherNormal), null));
        assertEquals(-1, queue.findPartner(boost, Arrays.asList(normal, anotherNormal), null));
        assertEquals(1, queue.findPartner(boost, Arrays.asList(normal, entry(queue, BuildUhcMode.BOWBOOST)), null));
        MatchQueue ranked = new MatchQueue(kit, true);
        EloHandler elo = allocate(EloHandler.class);
        Map<Set<UUID>, Map<KitType, Integer>> ratings = new HashMap<>();
        field(EloHandler.class, "eloData").set(elo, ratings);
        ratings.put(anotherNormal.getMembers(), Collections.singletonMap(kit, 1200));
        assertEquals(-1, ranked.findPartner(normal, Collections.singletonList(anotherNormal), elo));
        field(MatchQueueEntry.class, "timeJoined").set(normal, Instant.now().minusSeconds(40));
        assertEquals(1, ranked.findPartner(normal, Arrays.asList(boost, anotherNormal), elo));
        MatchQueue kbQueue = new MatchQueue(new KitType("NoMisPlace"), false);
        SoloMatchQueueEntry mine = new SoloMatchQueueEntry(kbQueue, UUID.randomUUID(), KbSelection.preset(KbSelection.MINEHQ));
        SoloMatchQueueEntry syuu = new SoloMatchQueueEntry(kbQueue, UUID.randomUUID(), KbSelection.preset(KbSelection.SYUU));
        assertEquals(1, kbQueue.findPartner(mine, Arrays.asList(syuu,
                new SoloMatchQueueEntry(kbQueue, UUID.randomUUID(), KbSelection.preset(KbSelection.MINEHQ))), null));
    }

    @Test public void populationSeparatesModesPoolsRankedStatusAndMatchStates() throws Exception {
        MatchQueue queue = new MatchQueue(kit, false);
        solo.put(kit, false, queue);
        queue.addToQueue(entry(queue, BuildUhcMode.NORMAL));
        queue.addToQueue(entry(queue, BuildUhcMode.BOWBOOST));
        queue.addToQueue(entry(queue, BuildUhcMode.BOWBOOST));
        MatchQueue teamQueue = new MatchQueue(kit, false);
        party.put(kit, false, teamQueue);
        Party group = allocate(Party.class);
        field(Party.class, "members").set(group, new HashSet<>(Arrays.asList(UUID.randomUUID(), UUID.randomUUID())));
        teamQueue.addToQueue(new PartyMatchQueueEntry(teamQueue, group, null, BuildUhcMode.BOWBOOST));
        match(kit, MatchKind.SOLO_QUEUE, false, BuildUhcMode.BOWBOOST, MatchState.COUNTDOWN, player(), player());
        match(kit, MatchKind.SOLO_QUEUE, false, BuildUhcMode.NORMAL, MatchState.IN_PROGRESS, player());
        match(kit, MatchKind.SOLO_QUEUE, true, BuildUhcMode.BOWBOOST, MatchState.IN_PROGRESS, player());
        match(kit, MatchKind.PARTY_QUEUE, false, BuildUhcMode.BOWBOOST, MatchState.IN_PROGRESS, player(), player());
        match(kit, MatchKind.BOT_DUEL, false, BuildUhcMode.BOWBOOST, MatchState.IN_PROGRESS, player());
        match(kit, MatchKind.SOLO_QUEUE, false, BuildUhcMode.BOWBOOST, MatchState.ENDING, player());
        match(new KitType("Other"), MatchKind.SOLO_QUEUE, false, BuildUhcMode.BOWBOOST, MatchState.IN_PROGRESS, player());
        assertPopulation(false, false, BuildUhcMode.NORMAL, 1, 1);
        assertPopulation(false, false, BuildUhcMode.BOWBOOST, 2, 2);
        assertPopulation(false, true, BuildUhcMode.BOWBOOST, 2, 2);
        assertPopulation(true, false, BuildUhcMode.BOWBOOST, 0, 1);
    }

    @Test public void menuRefreshesCountsAndClosingDoesNotSelect() throws Exception {
        AtomicReference<BuildUhcMode> selected = new AtomicReference<>();
        Map<BuildUhcMode, BuildUhcQueuePopulation> counts = new HashMap<>();
        counts.put(BuildUhcMode.NORMAL, new BuildUhcQueuePopulation(1, 0));
        counts.put(BuildUhcMode.BOWBOOST, new BuildUhcQueuePopulation(0, 0));
        SelectBuildUhcModeMenu menu = new SelectBuildUhcModeMenu(selected::set, counts::get);
        Map<Integer, Button> buttons = menu.getButtons(null);
        assertEquals(new HashSet<>(Arrays.asList(3, 5)), buttons.keySet());
        assertEquals(9, menu.size(buttons));
        assertTrue(menu.getPlaceholder());
        assertTrue(menu.getAutoUpdate());
        assertEquals(Material.LAVA_BUCKET, buttons.get(3).getMaterial(null));
        assertEquals(Material.BOW, buttons.get(5).getMaterial(null));
        assertEquals(2, buttons.get(3).getAmount(null));
        counts.put(BuildUhcMode.BOWBOOST, new BuildUhcQueuePopulation(30, 50));
        buttons = menu.getButtons(null);
        assertEquals(64, buttons.get(5).getAmount(null));
        assertEquals(2, buttons.get(5).getDescription(null).size());
        assertTrue(ChatColor.stripColor(buttons.get(5).getDescription(null).get(1)).endsWith("30"));
        assertTrue(new SelectBuildUhcModeMenu(selected::set, null).getButtons(null)
                .get(3).getDescription(null).isEmpty());
        TestPlayer player = player();
        menu.onClose(player, true);
        assertNull(selected.get());
        buttons.get(5).clicked(player, 5, ClickType.LEFT, null);
        assertEquals(BuildUhcMode.BOWBOOST, selected.get());
        assertEquals(1, player.closedInventories);
    }

    @Test public void contextsAndRequestsKeepModeAcrossCopiesAndLegacyDefaults() throws Exception {
        Set<String> range = new HashSet<>(Collections.singleton("Arena"));
        MatchContext context = new MatchContext(MatchKind.BOT_DUEL).withBuildUhcMode(BuildUhcMode.BOWBOOST)
                .withMapRange(range).withKbSelection(null);
        range.clear();
        assertEquals(BuildUhcMode.BOWBOOST, context.getBuildUhcMode());
        assertEquals(Collections.singleton("Arena"), context.getMapRange());
        assertEquals(BuildUhcMode.NORMAL, MatchContext.GENERIC.getBuildUhcMode());
        TestPlayer player = player();
        DuelInvite<UUID> invite = new DuelInvite<UUID>(player.id, UUID.randomUUID(), kit,
                context.getMapRange(), null, context.getBuildUhcMode()) {};
        assertEquals(BuildUhcMode.BOWBOOST, invite.getBuildUhcMode());
        PendingBotDuel pending = new PendingBotDuel(player.id, kit.getId(), BotDifficulty.NORMAL,
                20, "token", context.getMapRange(), null, context.getBuildUhcMode());
        assertEquals(BuildUhcMode.BOWBOOST, pending.getBuildUhcMode());
        assertEquals(BuildUhcMode.NORMAL, new PendingBotDuel(player.id, kit.getId(), BotDifficulty.NORMAL, 0, "old").getBuildUhcMode());
        MatchRequeueListener.pushData(player.id, kit, false, null, BuildUhcMode.BOWBOOST);
        @SuppressWarnings("unchecked") Map<UUID, MatchRequeueListener.RequeueData> requeues =
                (Map<UUID, MatchRequeueListener.RequeueData>) field(MatchRequeueListener.class, "requeueDataMap").get(null);
        assertEquals(BuildUhcMode.BOWBOOST, requeues.get(player.id).getBuildUhcMode());
        MatchRequeueListener.pushBotDuelData(player.id, kit, BotDifficulty.NORMAL, 20,
                context.getMapRange(), null, pending.getBuildUhcMode());
        assertTrue(requeues.get(player.id).isBotDuel());
        assertEquals(BuildUhcMode.BOWBOOST, requeues.get(player.id).getBuildUhcMode());
        MatchRequeueListener.removeData(player.id);
        assertEquals(BuildUhcMode.NORMAL, new MatchRequeueListener.RequeueData(kit, false, 30).getBuildUhcMode());
        assertEquals(BuildUhcMode.BOWBOOST, EventOptions.builder().kit(kit).teamSize(1).requiredTeams(4)
                .buildUhcMode(BuildUhcMode.BOWBOOST).build().getBuildUhcMode());
    }

    @Test public void onlyActiveLivingBowboostShootersEnableNativeSelfBoost() throws Exception {
        TestPlayer player = player();
        Match match = match(kit, MatchKind.SOLO_QUEUE, false, BuildUhcMode.BOWBOOST,
                MatchState.IN_PROGRESS, player);
        TestArrow arrow = allocate(TestArrow.class);
        EntityShootBowEvent shot = new EntityShootBowEvent(player, new org.bukkit.inventory.ItemStack(Material.BOW), arrow, 0.2F);
        arrow.shooter = player;
        BuildUhcBowListener listener = new BuildUhcBowListener();
        listener.onShoot(shot);
        assertTrue(arrow.selfBoost);
        arrow.shooter = player();
        listener.onShoot(shot);
        assertFalse(arrow.selfBoost);
        arrow.shooter = player;
        field(Match.class, "context").set(match, match.getContext().withBuildUhcMode(BuildUhcMode.NORMAL));
        listener.onShoot(shot);
        assertFalse(arrow.selfBoost);
        field(Match.class, "context").set(match, match.getContext().withBuildUhcMode(BuildUhcMode.BOWBOOST));
        field(Match.class, "state").set(match, MatchState.COUNTDOWN);
        listener.onShoot(shot);
        assertFalse(arrow.selfBoost);
        field(Match.class, "state").set(match, MatchState.IN_PROGRESS);
        field(Match.class, "teams").set(match, Collections.singletonList(new MatchTeam(Collections.emptySet())));
        listener.onShoot(shot);
        assertFalse(arrow.selfBoost);
        field(Match.class, "teams").set(match, Collections.singletonList(new MatchTeam(player.id)));
        shot.setCancelled(true);
        listener.onShoot(shot);
        assertFalse(arrow.selfBoost);
        shot.setCancelled(false);
        playing.remove(player.id);
        listener.onShoot(shot);
        assertFalse(arrow.selfBoost);
    }

    @Test public void arrowCleanupWaitsForNativeResultAndOnlyRemovesGroundedArrows() throws Exception {
        RecordingScheduler scheduler = allocate(RecordingScheduler.class);
        scheduler.pending = new ArrayList<>();
        field(CraftServer.class, "scheduler").set(server, scheduler);
        BasicPreventionListener listener = new BasicPreventionListener();
        TestArrow arrow = allocate(TestArrow.class);
        arrow.handle = allocate(net.minecraft.server.v1_7_R4.EntityArrow.class);
        listener.onProjectileHit(new ProjectileHitEvent(arrow));
        assertEquals(0, arrow.removals);
        scheduler.pending.remove(0).run();
        assertEquals(0, arrow.removals); // Buffered and rebounding arrows stay alive.
        listener.onProjectileHit(new ProjectileHitEvent(arrow));
        arrow.handle.inGround = true;
        scheduler.pending.remove(0).run();
        assertEquals(1, arrow.removals);
        arrow.dead = false;
        arrow.handle.inGround = false;
        listener.onProjectileHit(new ProjectileHitEvent(arrow));
        arrow.dead = true; // A successful native hit already removed the arrow.
        scheduler.pending.remove(0).run();
        assertEquals(1, arrow.removals);
    }

    @Test public void rematchRegistrationAndPartyReplayKeepOriginalMode() throws Exception {
        TestPlayer a = player(), b = player();
        Match match = match(kit, MatchKind.GENERIC, false, BuildUhcMode.BOWBOOST, MatchState.ENDING, a, b);
        field(Match.class, "allowRematches").set(match, true);
        field(Match.class, "context").set(match, match.getContext().withMapRange(Collections.singleton("Arena")));
        eu.bcz.micetpvp.arena.Arena arena = allocate(eu.bcz.micetpvp.arena.Arena.class);
        field(eu.bcz.micetpvp.arena.Arena.class, "schematic").set(arena, "Arena");
        field(Match.class, "arena").set(match, arena);
        RematchHandler handler = allocate(RematchHandler.class);
        Map<UUID, RematchData> rematches = new HashMap<>();
        field(RematchHandler.class, "rematches").set(handler, rematches);
        handler.registerRematches(match);
        assertEquals(2, rematches.size());
        assertEquals(BuildUhcMode.BOWBOOST, rematches.get(a.id).getBuildUhcMode());
        assertSame(match.getContext(), new PartyReplayData(match).getContext());
    }

    @Test public void broadcastInvitationContainsFixedModeAndDirectJoinCommand() throws Exception {
        TestPlayer player = player();
        MatchQueue queue = new MatchQueue(kit, false);
        queued.put(player.id, new SoloMatchQueueEntry(queue, player.id, null, BuildUhcMode.BOWBOOST));
        field(CraftServer.class, "playerView").set(server, Collections.singletonList(player));
        QueueInviteListener listener = new QueueInviteListener(queues);
        listener.onPlayerInteract(new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR,
                QueueItems.QUEUE_INVITE_ITEM, null, org.bukkit.block.BlockFace.SELF));
        assertTrue(player.invitation.toPlainText().contains("BuildUHC(BowBoost)"));
        BaseComponent button = player.invitation.getExtra().get(1);
        assertEquals("/_queuejoin BuildUHC unranked bowboost", button.getClickEvent().getValue());
        queued.put(player.id, new SoloMatchQueueEntry(queue, player.id, null, BuildUhcMode.NORMAL));
        assertEquals("/_queuejoin BuildUHC unranked bowboost", button.getClickEvent().getValue());
        QueueJoinClickCommand.execute(player, kit.getId(), "unranked", "invalid");
        assertTrue(player.messages.get(0).contains("normal or bowboost"));
        assertEquals(0, player.closedInventories);
    }

    private void assertSelfHitCancelled(TestPlayer player) throws Exception {
        EntityDamageByEntityEvent event = arrowDamage(player, player);
        new MatchGeneralListener().onEntityDamageByEntity(event);
        assertTrue(event.isCancelled());
    }

    private EntityDamageByEntityEvent arrowDamage(TestPlayer shooter, TestPlayer victim) throws Exception {
        TestArrow arrow = allocate(TestArrow.class);
        arrow.shooter = shooter;
        return new EntityDamageByEntityEvent(arrow, victim, DamageCause.PROJECTILE, 3.0);
    }

    private SoloMatchQueueEntry entry(MatchQueue queue, BuildUhcMode mode) {
        return new SoloMatchQueueEntry(queue, UUID.randomUUID(), null, mode);
    }

    private Match match(KitType type, MatchKind kind, boolean ranked, BuildUhcMode mode,
            MatchState state, TestPlayer... players) throws Exception {
        Match match = allocate(Match.class);
        field(Match.class, "kitType").set(match, type);
        field(Match.class, "ranked").set(match, ranked);
        field(Match.class, "state").set(match, state);
        field(Match.class, "context").set(match, new MatchContext(kind).withBuildUhcMode(mode));
        field(Match.class, "lastDamagers").set(match, new HashMap<UUID, UUID>());
        List<MatchTeam> teams = new ArrayList<>();
        for (TestPlayer player : players) {
            teams.add(new MatchTeam(player.id));
            playing.put(player.id, match);
        }
        field(Match.class, "teams").set(match, teams);
        matches.add(match);
        return match;
    }

    private void assertPopulation(boolean ranked, boolean isParty, BuildUhcMode mode, int queued, int fighting) {
        BuildUhcQueuePopulation counts = queues.getBuildUhcPopulation(kit, ranked, isParty, mode);
        assertEquals(queued, counts.getQueued());
        assertEquals(fighting, counts.getFighting());
    }

    private TestPlayer player() throws Exception {
        TestPlayer player = allocate(TestPlayer.class);
        player.id = UUID.randomUUID();
        player.messages = new ArrayList<>();
        return player;
    }

    public static class TestPlayer extends CraftPlayer {
        UUID id;
        List<String> messages;
        BaseComponent invitation;
        int closedInventories;
        public TestPlayer() { super(null, null); }
        @Override public UUID getUniqueId() { return id; }
        @Override public boolean isOnline() { return true; }
        @Override public void sendMessage(String message) { messages.add(message); }
        @Override public void closeInventory() { closedInventories++; }
        @Override public Player.Spigot spigot() {
            return new Player.Spigot() {
                @Override public void sendMessage(BaseComponent message) { invitation = message; }
            };
        }
    }

    public static class TestArrow extends CraftArrow {
        ProjectileSource shooter;
        boolean selfBoost;
        boolean dead;
        int removals;
        net.minecraft.server.v1_7_R4.EntityArrow handle;
        public TestArrow() { super(null, null); }
        @Override public ProjectileSource getShooter() { return shooter; }
        @Override public net.minecraft.server.v1_7_R4.EntityArrow getHandle() { return handle; }
        @Override public boolean isDead() { return dead; }
        @Override public void remove() { removals++; dead = true; }
        @Override public Arrow.Spigot spigot() {
            return new Arrow.Spigot() {
                @Override public boolean isSelfBoostEnabled() { return selfBoost; }
                @Override public void setSelfBoostEnabled(boolean enabled) { selfBoost = enabled; }
            };
        }
    }

    public static class RecordingScheduler extends CraftScheduler {
        List<Runnable> pending;
        @Override public BukkitTask runTask(Plugin plugin, Runnable runnable) {
            pending.add(runnable);
            return null;
        }
    }

    private static Object proxy(Class<?> type, Object result) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, method, args) -> result);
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
