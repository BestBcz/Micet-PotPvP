package eu.bcz.micetpvp.testutil;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.event.*;
import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.queue.*;
import eu.bcz.micetpvp.rematch.*;
import eu.bcz.micetpvp.setting.SettingHandler;
import net.frozenorb.qlib.qLib;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.*;
import org.bukkit.craftbukkit.v1_8_R3.CraftServer;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_8_R3.scheduler.CraftScheduler;
import net.minecraft.server.v1_8_R3.DedicatedPlayerList;
import net.minecraft.server.v1_8_R3.DedicatedServer;
import net.minecraft.server.v1_8_R3.Entity;
import net.minecraft.server.v1_8_R3.EntityPlayer;
import net.minecraft.server.v1_8_R3.MinecraftServer;
import net.minecraft.server.v1_8_R3.PlayerList;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginLogger;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.mockito.Matchers.*;
import static org.mockito.Mockito.*;

/** Production handlers with isolated Bukkit state and a deterministic tick scheduler. */
public final class PostMatchFixture implements AutoCloseable {
    public final MicetPvP plugin;
    public final KitType kit;
    public final MatchHandler matches;
    public final QueueHandler queues;
    public final DuelHandler duels;
    public final RematchHandler rematches;
    public final PostMatchItemController buttons;
    public final EventManager events;
    public final Ticks ticks = new Ticks();
    public final Map<UUID, Match> playing = new HashMap<>(), spectating = new HashMap<>();
    public final Map<UUID, SoloMatchQueueEntry> queued = new HashMap<>();
    public final Map<UUID, Player> players = new HashMap<>();
    public final Map<UUID, Inventory> inventories = new HashMap<>();
    private final Map<UUID, EntityPlayer> entityPlayers = new HashMap<>();
    private final List<CraftPlayer> onlinePlayers = new ArrayList<>();
    private final Object previousServer, previousPlugin, previousQlib;
    private final boolean previousAsyncNametags;
    private final Map<Object, Object> nametagUpdates, previousNametagUpdates;

    @SuppressWarnings("unchecked")
    public PostMatchFixture() throws Exception {
        previousServer = field(Bukkit.class, "server").get(null);
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        CraftServer server = allocate(CraftServer.class);
        DedicatedServer console = allocate(DedicatedServer.class);
        field(MinecraftServer.class, "primaryThread").set(console, Thread.currentThread());
        field(CraftServer.class, "console").set(server, console);
        DedicatedPlayerList playerList = allocate(DedicatedPlayerList.class);
        field(PlayerList.class, "j").set(playerList, entityPlayers);
        field(CraftServer.class, "playerList").set(server, playerList);
        field(CraftServer.class, "playerView").set(server, onlinePlayers);
        field(CraftServer.class, "scheduler").set(server, ticks.scheduler);
        field(CraftServer.class, "pluginManager").set(server, mock(PluginManager.class));
        field(CraftServer.class, "servicesManager").set(server, mock(ServicesManager.class));
        field(CraftServer.class, "logger").set(server, Logger.getLogger("PostMatchFixture"));
        field(CraftServer.class, "serverVersion").set(server, "Test server (MC: 1.8.8)");
        field(CraftServer.class, "bukkitVersion").set(server, "1.8.8-R0.1-SNAPSHOT");
        field(Bukkit.class, "server").set(null, server);
        previousQlib = field(qLib.class, "instance").get(null);
        qLib qlib = allocate(qLib.class);
        field(JavaPlugin.class, "server").set(qlib, server);
        field(qLib.class, "instance").set(null, qlib);
        previousAsyncNametags = field(FrozenNametagHandler.class, "async").getBoolean(null);
        field(FrozenNametagHandler.class, "async").setBoolean(null, true);
        nametagUpdates = (Map<Object, Object>) field(Class.forName("net.frozenorb.qlib.nametag.NametagThread"), "pendingUpdates").get(null);
        previousNametagUpdates = new HashMap<>(nametagUpdates);
        kit = kit();
        set(kit, "id", "NODEBUFF");
        plugin = allocate(MicetPvP.class);
        field(JavaPlugin.class, "server").set(plugin, server);
        field(JavaPlugin.class, "description").set(plugin,
                new PluginDescriptionFile("MicetPvP-test", "1", MicetPvP.class.getName()));
        field(JavaPlugin.class, "logger").set(plugin, new PluginLogger(plugin));
        field(MicetPvP.class, "instance").set(null, plugin);
        matches = allocate(MatchHandler.class);
        set(matches, "playingMatchCache", playing); set(matches, "spectatingMatchCache", spectating);
        set(matches, "hostedMatches", new HashSet<Match>()); set(plugin, "matchHandler", matches);
        PartyHandler parties = allocate(PartyHandler.class);
        set(parties, "playerPartyCache", new HashMap<>()); set(plugin, "partyHandler", parties);
        FollowHandler follow = allocate(FollowHandler.class);
        set(follow, "followingData", new HashMap<>()); set(plugin, "followHandler", follow);
        LobbyHandler lobby = allocate(LobbyHandler.class);
        set(lobby, "spectatorMode", new HashSet<>()); set(lobby, "returnedToLobby", new HashMap<>());
        set(plugin, "lobbyHandler", lobby);
        SettingHandler settings = allocate(SettingHandler.class);
        set(settings, "settingsData", new HashMap<>()); set(plugin, "settingHandler", settings);
        eu.bcz.micetpvp.util.MessageConfig messages = mock(eu.bcz.micetpvp.util.MessageConfig.class);
        when(messages.get(anyString())).thenAnswer(call -> (String) call.getArguments()[0]);
        set(plugin, "messageConfig", messages);
        // Exercise a real startup rejection without loading WorldEdit's PluginClassLoader-only singleton.
        matches.setUnrankedMatchesDisabled(true);
        queues = allocate(QueueHandler.class);
        set(queues, "soloQueueCache", queued); set(queues, "partyQueueCache", new HashMap<>());
        Table<KitType, Boolean, MatchQueue> solo = HashBasedTable.create();
        solo.put(kit, false, queue(false)); solo.put(kit, true, queue(true));
        set(queues, "soloQueues", solo); set(queues, "partyQueues", HashBasedTable.create());
        set(plugin, "queueHandler", queues);
        duels = new DuelHandler(); set(plugin, "duelHandler", duels);
        rematches = new RematchHandler(); set(plugin, "rematchHandler", rematches);
        buttons = new PostMatchItemController(plugin); set(plugin, "postMatchItemController", buttons);
        events = new EventManager(plugin, EventConfig.loadBundledDefault(), System::currentTimeMillis, null);
        set(plugin, "eventManager", events);
    }

    public Player player(String name, int heldSlot) throws Exception {
        UUID uuid = UUID.randomUUID();
        CraftPlayer player = mock(CraftPlayer.class);
        when(player.getUniqueId()).thenReturn(uuid); when(player.getName()).thenReturn(name);
        when(player.isOnline()).thenReturn(true);
        when(player.spigot()).thenReturn(mock(Player.Spigot.class));
        Inventory inventory = new Inventory(heldSlot);
        when(player.getInventory()).thenReturn(inventory.bukkit);
        when(player.getItemInHand()).thenAnswer(call -> inventory.contents[inventory.held]);
        players.put(uuid, player); inventories.put(uuid, inventory);
        EntityPlayer handle = allocate(EntityPlayer.class);
        field(Entity.class, "bukkitEntity").set(handle, player);
        entityPlayers.put(uuid, handle); onlinePlayers.add(player);
        return player;
    }

    public Match ending(Player winner, Player loser, boolean ranked) throws Exception {
        Match match = match(kit, MatchContext.GENERIC, ranked, 0,
                Collections.singletonList(winner.getUniqueId()), Collections.singletonList(loser.getUniqueId()));
        set(match, "state", MatchState.ENDING); set(match, "allowRematches", !ranked);
        set(match, "spectators", new HashSet<>(Collections.singletonList(loser.getUniqueId())));
        Arena arena = new Arena(); set(arena, "schematic", "map-a"); set(match, "arena", arena);
        set(match.getTeams().get(1), "aliveMembers", new HashSet<UUID>());
        playing.put(winner.getUniqueId(), match); spectating.put(loser.getUniqueId(), match);
        rematches.registerRematches(match);
        return match;
    }

    public MatchQueue queue(boolean ranked) throws Exception {
        MatchQueue queue = allocate(MatchQueue.class);
        set(queue, "kitType", kit); set(queue, "ranked", ranked);
        set(queue, "entries", new CopyOnWriteArrayList<MatchQueueEntry>());
        return queue;
    }

    public SoloMatchQueueEntry enqueue(Player player, boolean ranked) throws Exception {
        SoloMatchQueueEntry entry = allocate(SoloMatchQueueEntry.class);
        field(MatchQueueEntry.class, "queue").set(entry, queue(ranked));
        set(entry, "player", player.getUniqueId());
        queued.put(player.getUniqueId(), entry);
        return entry;
    }

    public void event(Player participant) throws Exception {
        EventSession session = new EventSession(1, events, EventType.SUMO, EventScope.PUBLIC,
                participant.getUniqueId(), participant.getName(), null, EventOptions.builder().build(), new SumoMode());
        session.setState(EventState.RUNNING);
        session.registerParticipantInternal(participant.getUniqueId());
    }

    public static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }

    @Override public void close() throws Exception {
        buttons.clear(); events.shutdown();
        nametagUpdates.clear(); nametagUpdates.putAll(previousNametagUpdates);
        field(FrozenNametagHandler.class, "async").setBoolean(null, previousAsyncNametags);
        field(qLib.class, "instance").set(null, previousQlib);
        field(Bukkit.class, "server").set(null, previousServer);
        field(MicetPvP.class, "instance").set(null, previousPlugin);
    }

    public static final class Inventory {
        public final PlayerInventory bukkit = mock(PlayerInventory.class);
        public final ItemStack[] contents = new ItemStack[36];
        public ItemStack[] armor = new ItemStack[4];
        public int held, clears, armorChanges;

        private Inventory(int heldSlot) {
            held = heldSlot;
            when(bukkit.getHeldItemSlot()).thenAnswer(call -> held);
            doAnswer(call -> { held = (Integer) call.getArguments()[0]; return null; })
                    .when(bukkit).setHeldItemSlot(anyInt());
            when(bukkit.getItem(anyInt())).thenAnswer(call -> contents[(Integer) call.getArguments()[0]]);
            when(bukkit.getContents()).thenAnswer(call -> contents.clone());
            when(bukkit.getArmorContents()).thenAnswer(call -> armor.clone());
            doAnswer(call -> { contents[(Integer) call.getArguments()[0]] = (ItemStack) call.getArguments()[1]; return null; })
                    .when(bukkit).setItem(anyInt(), any(ItemStack.class));
            doAnswer(call -> { clears++; Arrays.fill(contents, null); return null; }).when(bukkit).clear();
            doAnswer(call -> {
                armorChanges++;
                ItemStack[] next = (ItemStack[]) call.getArguments()[0];
                // CraftInventoryPlayer treats setArmorContents(null) as clearing four slots.
                armor = next == null ? new ItemStack[4] : next;
                return null;
            }).when(bukkit).setArmorContents(any(ItemStack[].class));
        }
    }

    public static final class Ticks {
        public final CraftScheduler scheduler = mock(CraftScheduler.class);
        private final PriorityQueue<Task> tasks = new PriorityQueue<>(Comparator.comparingLong(task -> task.at));
        private long now;

        private Ticks() {
            when(scheduler.runTaskLater(any(Plugin.class), any(Runnable.class), anyLong())).thenAnswer(call ->
                    schedule((Runnable) call.getArguments()[1], (Long) call.getArguments()[2], 0));
            when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong())).thenAnswer(call ->
                    schedule((Runnable) call.getArguments()[1], (Long) call.getArguments()[2], (Long) call.getArguments()[3]));
        }

        private BukkitTask schedule(Runnable action, long delay, long period) {
            Task task = new Task(); task.at = now + delay; task.action = action; task.period = period;
            tasks.add(task); return mock(BukkitTask.class);
        }

        public void advance(long ticks) {
            long target = now + ticks;
            while (!tasks.isEmpty() && tasks.peek().at <= target) {
                Task task = tasks.remove(); now = task.at; task.action.run();
                if (task.period > 0) { task.at = now + task.period; tasks.add(task); }
            }
            now = target;
        }

        private static final class Task {
            private long at, period;
            private Runnable action;
        }
    }
}
