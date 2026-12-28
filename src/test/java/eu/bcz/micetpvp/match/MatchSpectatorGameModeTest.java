package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.event.*;
import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.match.listener.SpectatorPreventionListener;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import eu.bcz.micetpvp.util.MessageConfig;
import eu.revils.revilspvp.kt.uuid.RedisUUIDCache;
import eu.revils.revilspvp.kt.uuid.UUIDCache;
import eu.revils.revilspvp.kt.visibility.VisibilityEngine;
import net.frozenorb.qlib.qLib;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemFactory;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.any;
import static org.mockito.Matchers.anyString;
import static org.mockito.Mockito.*;

public class MatchSpectatorGameModeTest {

    private Object previousServer;
    private Object previousPlugin;
    private Object previousQLib;
    private boolean previousNametagInitiated;
    private World world;
    private Match match;
    private MatchHandler matchHandler;

    @Before
    public void setup() throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        previousServer = serverField.get(null);

        Server server = mock(Server.class);
        PluginManager pluginManager = mock(PluginManager.class);
        BukkitScheduler scheduler = mock(BukkitScheduler.class);
        when(server.getPluginManager()).thenReturn(pluginManager);
        when(server.getScheduler()).thenReturn(scheduler);
        when(server.getOnlinePlayers()).thenReturn(Collections.emptyList());
        when(server.getItemFactory()).thenReturn(CraftItemFactory.instance());
        serverField.set(null, server);

        Field qlibField = qLib.class.getDeclaredField("instance");
        qlibField.setAccessible(true);
        previousQLib = qlibField.get(null);
        qLib stubQLib = allocate(qLib.class);
        Field pluginServer = JavaPlugin.class.getDeclaredField("server");
        pluginServer.setAccessible(true);
        pluginServer.set(stubQLib, server);
        qlibField.set(null, stubQLib);

        Field nametagInitiated = FrozenNametagHandler.class.getDeclaredField("initiated");
        nametagInitiated.setAccessible(true);
        previousNametagInitiated = nametagInitiated.getBoolean(null);
        nametagInitiated.setBoolean(null, false);

        Field instanceField = MicetPvP.class.getDeclaredField("instance");
        instanceField.setAccessible(true);
        previousPlugin = instanceField.get(null);

        world = mock(World.class);
        Location spawn = new Location(world, 0.5D, 65.0D, 0.5D);
        Arena arena = allocate(Arena.class);
        set(arena, "spectatorSpawn", spawn);

        match = MatchFixtures.match(MatchFixtures.kit(), MatchContext.GENERIC, false, -1,
                Collections.singletonList(UUID.randomUUID()),
                Collections.singletonList(UUID.randomUUID()));
        set(match, "state", MatchState.IN_PROGRESS);
        set(match, "arena", arena);
        set(match, "spectators", new HashSet<UUID>());
        set(match, "spectatorMessagesUsed", new HashSet<UUID>());

        matchHandler = allocate(MatchHandler.class);
        set(matchHandler, "playingMatchCache", new HashMap<UUID, Match>());
        set(matchHandler, "spectatingMatchCache", new HashMap<UUID, Match>());

        SettingHandler settingHandler = allocate(SettingHandler.class);
        set(settingHandler, "settingsData", new ConcurrentHashMap<UUID, Map<Setting, Boolean>>());

        MessageConfig messageConfig = mock(MessageConfig.class);
        when(messageConfig.get(anyString())).thenReturn("");

        VisibilityEngine visibilityEngine = new VisibilityEngine();
        UUIDCache uuidCache = allocate(RedisUUIDCache.class);
        Field uuidToName = UUIDCache.class.getDeclaredField("uuidToName");
        uuidToName.setAccessible(true);
        uuidToName.set(uuidCache, new ConcurrentHashMap<UUID, String>());

        MicetPvP plugin = allocate(MicetPvP.class);
        set(plugin, "matchHandler", matchHandler);
        set(plugin, "settingHandler", settingHandler);
        set(plugin, "messageConfig", messageConfig);
        set(plugin, "visibilityEngine", visibilityEngine);
        set(plugin, "uuidCache", uuidCache);
        instanceField.set(null, plugin);
    }

    @After
    public void cleanup() throws Exception {
        if (MicetPvP.getInstance() != null && MicetPvP.getInstance().getEventManager() != null) {
            MicetPvP.getInstance().getEventManager().shutdown();
        }
        Field nametagInitiated = FrozenNametagHandler.class.getDeclaredField("initiated");
        nametagInitiated.setAccessible(true);
        nametagInitiated.setBoolean(null, previousNametagInitiated);

        Field qlibField = qLib.class.getDeclaredField("instance");
        qlibField.setAccessible(true);
        qlibField.set(null, previousQLib);

        Field instanceField = MicetPvP.class.getDeclaredField("instance");
        instanceField.setAccessible(true);
        instanceField.set(null, previousPlugin);

        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        serverField.set(null, previousServer);
    }

    @Test
    public void eliminatedPlayerStaysInSurvivalWithoutFlight() {
        Player player = mockPlayer(GameMode.SURVIVAL);

        match.addSpectator(player, null, true);

        verify(player, never()).setGameMode(GameMode.CREATIVE);
        verify(player, never()).setGameMode(GameMode.SURVIVAL); // already SURVIVAL -> no gameMode packet!
        verify(player).setAllowFlight(false);
        verify(player).setFlying(false);
        verify(player, never()).setAllowFlight(true);
        verify(player, never()).setFlying(true);
    }

    @Test
    public void activeExternalSpectatorEntersCreativeWithFlight() {
        Player spectator = mockPlayer(GameMode.SURVIVAL);

        match.addSpectator(spectator, null, false);

        verify(spectator).setGameMode(GameMode.CREATIVE);
        verify(spectator).setAllowFlight(true);
        verify(spectator).setFlying(true);
    }

    @Test
    public void spectatorPreventionBlocksContainerInteractionWhileAllowingHotbarItems() {
        Player spectator = mockPlayer(GameMode.CREATIVE);
        matchHandler.getSpectatingMatchCache().put(spectator.getUniqueId(), match);

        SpectatorPreventionListener listener = new SpectatorPreventionListener();

        Block chest = mock(Block.class);
        when(chest.getType()).thenReturn(Material.CHEST);
        PlayerInteractEvent rightClickBlock = new PlayerInteractEvent(
                spectator, Action.RIGHT_CLICK_BLOCK, new ItemStack(Material.REDSTONE), chest, BlockFace.UP);
        listener.onSpectatorBlockInteract(rightClickBlock);
        assertEquals(Event.Result.DENY, rightClickBlock.useInteractedBlock());
        assertNotEquals("Spectator hotbar item use must remain allowed",
                Event.Result.DENY, rightClickBlock.useItemInHand());

        PlayerInteractEvent plate = new PlayerInteractEvent(
                spectator, Action.PHYSICAL, null, chest, BlockFace.UP);
        listener.onSpectatorBlockInteract(plate);
        assertTrue(plate.isCancelled());
    }

    @Test
    public void unifiedEventSpectatorModeDistinguishesExternalMenuVsInEvent() throws Exception {
        EventManager eventManager = new EventManager(MicetPvP.getInstance(), EventConfig.loadBundledDefault(), System::currentTimeMillis, null);
        set(MicetPvP.getInstance(), "eventManager", eventManager);

        Arena arena = allocate(Arena.class);
        set(arena, "spectatorSpawn", new Location(world, 0.5D, 65.0D, 0.5D));

        Player host = mockPlayer(GameMode.SURVIVAL);
        EventSession session = new EventSession(1, eventManager, EventType.SUMO, EventScope.PUBLIC,
                host.getUniqueId(), host.getName(), null, EventOptions.builder().build(), new SumoMode());
        session.setArena(arena);
        session.setState(EventState.RUNNING);

        Player eliminatedPlayer = mockPlayer(GameMode.SURVIVAL);
        session.addSpectator(eliminatedPlayer, false);
        verify(eliminatedPlayer).setGameMode(GameMode.SURVIVAL);
        verify(eliminatedPlayer).setAllowFlight(true);
        verify(eliminatedPlayer).setFlying(true);

        Player activeSpectator = mockPlayer(GameMode.SURVIVAL);
        session.addSpectator(activeSpectator, true);
        verify(activeSpectator).setGameMode(GameMode.CREATIVE);
        verify(activeSpectator).setAllowFlight(true);
        verify(activeSpectator).setFlying(true);

        // Verify registered EventProtectionListener blocks breaking/placing by creative event spectators
        EventProtectionListener listeners = new EventProtectionListener(eventManager);
        Block block = mock(Block.class);
        BlockBreakEvent breakEvent = new BlockBreakEvent(block, activeSpectator);
        listeners.onBlockBreak(breakEvent);
        assertTrue(breakEvent.isCancelled());

        BlockPlaceEvent placeEvent = new BlockPlaceEvent(block, null, block, null, activeSpectator, true);
        listeners.onBlockPlace(placeEvent);
        assertTrue(placeEvent.isCancelled());
    }

    private static Player mockPlayer(GameMode initialMode) {
        Player player = mock(Player.class);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getName()).thenReturn("SpecTester");
        when(player.getDisplayName()).thenReturn("SpecTester");
        when(player.getGameMode()).thenReturn(initialMode);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getMaxHealth()).thenReturn(20.0D);
        when(player.getActivePotionEffects()).thenReturn(Collections.emptyList());
        when(player.isOnline()).thenReturn(true);
        return player;
    }
}
