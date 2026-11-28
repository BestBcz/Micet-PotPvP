package eu.bcz.micetpvp.match.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.queue.PartyMatchQueueEntry;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.queue.SoloMatchQueueEntry;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import eu.bcz.micetpvp.util.MessageConfig;
import eu.revils.revilspvp.kt.uuid.RedisUUIDCache;
import eu.revils.revilspvp.kt.uuid.UUIDCache;
import eu.revils.revilspvp.kt.visibility.VisibilityEngine;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import net.frozenorb.qlib.qLib;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.craftbukkit.v1_7_R4.inventory.CraftItemFactory;
import org.bukkit.entity.Player;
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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.anyString;
import static org.mockito.Mockito.*;

public class SpectateCommandTest {

    private Object previousServer;
    private Object previousPlugin;
    private Object previousQLib;
    private boolean previousNametagInitiated;

    private Server server;
    private World world;
    private MatchHandler matchHandler;
    private SettingHandler settingHandler;
    private Map<UUID, Map<Setting, Boolean>> settingsData;
    private Map<UUID, Match> playingMatchCache;
    private Map<UUID, Match> spectatingMatchCache;

    @Before
    public void setup() throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        previousServer = serverField.get(null);

        server = mock(Server.class);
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

        matchHandler = allocate(MatchHandler.class);
        playingMatchCache = new ConcurrentHashMap<>();
        spectatingMatchCache = new ConcurrentHashMap<>();
        set(matchHandler, "playingMatchCache", playingMatchCache);
        set(matchHandler, "spectatingMatchCache", spectatingMatchCache);

        settingHandler = allocate(SettingHandler.class);
        settingsData = new ConcurrentHashMap<>();
        set(settingHandler, "settingsData", settingsData);

        PartyHandler partyHandler = allocate(PartyHandler.class);
        set(partyHandler, "playerPartyCache", new ConcurrentHashMap<UUID, Party>());

        QueueHandler queueHandler = allocate(QueueHandler.class);
        set(queueHandler, "soloQueueCache", new ConcurrentHashMap<UUID, SoloMatchQueueEntry>());
        set(queueHandler, "partyQueueCache", new ConcurrentHashMap<Party, PartyMatchQueueEntry>());

        FollowHandler followHandler = allocate(FollowHandler.class);
        set(followHandler, "followingData", new ConcurrentHashMap<UUID, UUID>());

        MessageConfig messageConfig = mock(MessageConfig.class);
        when(messageConfig.get(anyString())).thenAnswer(invocation -> (String) invocation.getArguments()[0]);

        VisibilityEngine visibilityEngine = new VisibilityEngine();
        UUIDCache uuidCache = allocate(RedisUUIDCache.class);
        Field uuidToName = UUIDCache.class.getDeclaredField("uuidToName");
        uuidToName.setAccessible(true);
        uuidToName.set(uuidCache, new ConcurrentHashMap<UUID, String>());

        MicetPvP plugin = allocate(MicetPvP.class);
        set(plugin, "matchHandler", matchHandler);
        set(plugin, "settingHandler", settingHandler);
        set(plugin, "partyHandler", partyHandler);
        set(plugin, "queueHandler", queueHandler);
        set(plugin, "followHandler", followHandler);
        set(plugin, "messageConfig", messageConfig);
        set(plugin, "visibilityEngine", visibilityEngine);
        set(plugin, "uuidCache", uuidCache);
        instanceField.set(null, plugin);
    }

    @After
    public void cleanup() throws Exception {
        Field cooldownsField = SpectateCommand.class.getDeclaredField("cooldowns");
        cooldownsField.setAccessible(true);
        ((Map<?, ?>) cooldownsField.get(null)).clear();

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
    public void settingHandlerReturnsDefaultWhenPlayerIsNull() {
        assertEquals(Setting.ALLOW_SPECTATORS.getDefaultValue(),
                settingHandler.getSetting(null, Setting.ALLOW_SPECTATORS));
        assertEquals(Setting.NIGHT_MODE.getDefaultValue(),
                settingHandler.getSetting(null, Setting.NIGHT_MODE));
    }

    @Test
    public void spectateEndingMatchWithOfflineOpponentDoesNotThrow() throws Exception {
        Player sender = mockPlayer("luxiaoyu10");
        Player target = mockPlayer("Djanely");
        UUID offlineOpponent = UUID.randomUUID();

        Match match = createMatch(target.getUniqueId(), offlineOpponent, MatchState.ENDING);
        playingMatchCache.put(target.getUniqueId(), match);
        when(server.getPlayer(target.getUniqueId())).thenReturn(target);
        when(server.getPlayer(offlineOpponent)).thenReturn(null);

        SpectateCommand.spectate(sender, target);

        verify(sender).sendMessage("match.no-longer-available");
        assertFalse(match.isSpectator(sender.getUniqueId()));
    }

    @Test
    public void spectateInProgressMatchWithOfflineOpponentHandlesNullPlayerSafely() throws Exception {
        Player sender = mockPlayer("luxiaoyu10");
        Player teamAPlayer = mockPlayer("Djanely");
        UUID offlineTeamB = UUID.randomUUID();

        Match match = createMatch(teamAPlayer.getUniqueId(), offlineTeamB, MatchState.IN_PROGRESS);
        playingMatchCache.put(teamAPlayer.getUniqueId(), match);
        when(server.getPlayer(teamAPlayer.getUniqueId())).thenReturn(teamAPlayer);
        when(server.getPlayer(offlineTeamB)).thenReturn(null);

        SpectateCommand.spectate(sender, teamAPlayer);

        assertTrue(match.isSpectator(sender.getUniqueId()));
    }

    @Test
    public void spectateInProgressMatchStillBlocksWhenOnlineParticipantDisallowsSpectators() throws Exception {
        Player sender = mockPlayer("luxiaoyu10");
        Player teamAPlayer = mockPlayer("Djanely");
        Player existingSpectator = mockPlayer("Watcher");
        UUID offlineTeamB = UUID.randomUUID();

        Match match = createMatch(teamAPlayer.getUniqueId(), offlineTeamB, MatchState.IN_PROGRESS);
        spectatingMatchCache.put(existingSpectator.getUniqueId(), match);
        match.getSpectators().add(existingSpectator.getUniqueId());
        when(server.getPlayer(teamAPlayer.getUniqueId())).thenReturn(teamAPlayer);
        when(server.getPlayer(offlineTeamB)).thenReturn(null);

        Map<Setting, Boolean> teamASettings = new HashMap<>();
        teamASettings.put(Setting.ALLOW_SPECTATORS, false);
        settingsData.put(teamAPlayer.getUniqueId(), teamASettings);

        SpectateCommand.spectate(sender, existingSpectator);

        verify(sender).sendMessage("match.spectate.not-all-allowed");
        assertFalse(match.isSpectator(sender.getUniqueId()));
    }

    private Match createMatch(UUID teamAMember, UUID teamBMember, MatchState state) throws Exception {
        Location spawn = new Location(world, 0.5D, 65.0D, 0.5D);
        Arena arena = allocate(Arena.class);
        set(arena, "spectatorSpawn", spawn);

        Match match = MatchFixtures.match(MatchFixtures.kit(), MatchContext.GENERIC, false, -1,
                Collections.singletonList(teamAMember),
                Collections.singletonList(teamBMember));
        set(match, "state", state);
        set(match, "arena", arena);
        set(match, "spectators", new HashSet<UUID>());
        set(match, "spectatorMessagesUsed", new HashSet<UUID>());
        return match;
    }

    private Player mockPlayer(String name) {
        Player player = mock(Player.class);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getName()).thenReturn(name);
        when(player.getDisplayName()).thenReturn(name);
        when(player.getLocation()).thenReturn(new Location(world, 0.5D, 65.0D, 0.5D));
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getMaxHealth()).thenReturn(20.0D);
        when(player.getActivePotionEffects()).thenReturn(Collections.emptyList());
        when(player.isOnline()).thenReturn(true);
        return player;
    }
}
