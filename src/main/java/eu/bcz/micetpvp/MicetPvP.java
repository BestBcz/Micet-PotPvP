package eu.bcz.micetpvp;

import java.io.IOException;
import java.time.Instant;
import java.util.Calendar;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import com.comphenix.protocol.ProtocolLibrary;
import com.google.common.util.concurrent.ThreadFactoryBuilder;
import com.mongodb.MongoClientOptions;
import com.mongodb.MongoCredential;
import com.mongodb.ServerAddress;
import com.qrakn.morpheus.Morpheus;
import com.qrakn.morpheus.game.event.GameEvent;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.freeze.PlayerFreezeHandler;
import eu.bcz.micetpvp.kit.KitHandler;
import eu.bcz.micetpvp.leaderboard.LeaderboardHologramHandler;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.morpheus.EventTask;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.revils.revilspvp.kt.menu.ButtonListeners;
import eu.revils.revilspvp.kt.protocol.InventoryAdapter;
import eu.revils.revilspvp.kt.protocol.LagCheck;
import eu.revils.revilspvp.kt.protocol.PingAdapter;
import eu.revils.revilspvp.kt.uuid.RedisUUIDCache;
import eu.revils.revilspvp.kt.redis.RedisCredentials;
import eu.revils.revilspvp.kt.command.CommandHandler;
import eu.revils.revilspvp.kt.redis.Redis;

import eu.revils.revilspvp.kt.util.serialization.*;
import eu.revils.revilspvp.kt.uuid.UUIDCache;
import eu.revils.revilspvp.kt.visibility.VisibilityEngine;
import eu.bcz.micetpvp.morpheus.EventListeners;
import eu.bcz.micetpvp.Micet.listener.MatchRequeueListener;
import eu.bcz.micetpvp.pvpclasses.PvPClassHandler;
import eu.bcz.micetpvp.pvpclasses.PvPClasses;
import eu.bcz.micetpvp.tournament.TournamentHandler;
import eu.bcz.micetpvp.util.event.HalfHourEvent;
import eu.bcz.micetpvp.util.event.HourEvent;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import net.frozenorb.qlib.scoreboard.FrozenScoreboardHandler;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.libs.com.google.gson.Gson;
import org.bukkit.craftbukkit.libs.com.google.gson.GsonBuilder;
import org.bukkit.craftbukkit.libs.com.google.gson.TypeAdapter;
import org.bukkit.craftbukkit.libs.com.google.gson.stream.JsonReader;
import org.bukkit.craftbukkit.libs.com.google.gson.stream.JsonWriter;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;
import com.mongodb.MongoClient;
import com.mongodb.client.MongoDatabase;
import lombok.Getter;
import net.frozenorb.chunksnapshot.ChunkSnapshot;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.kittype.KitTypeJsonAdapter;
import eu.bcz.micetpvp.kittype.KitTypeParameterType;
import eu.bcz.micetpvp.listener.BasicPreventionListener;
import eu.bcz.micetpvp.listener.BowHealthListener;
import eu.bcz.micetpvp.listener.NightModeListener;
import eu.bcz.micetpvp.listener.PearlCooldownListener;
import eu.bcz.micetpvp.listener.RankedMatchQualificationListener;
import eu.bcz.micetpvp.listener.TabCompleteListener;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.nametag.MicetPvPNametagProvider;
import eu.bcz.micetpvp.postmatchinv.PostMatchInvHandler;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.rematch.RematchHandler;
import eu.bcz.micetpvp.scoreboard.MicetPvPScoreboardConfiguration;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.statistics.StatisticsHandler;
import eu.bcz.micetpvp.util.AutomaticRestartHandler;
import org.spigotmc.SpigotConfig;

public final class MicetPvP extends JavaPlugin {

    private static MicetPvP instance;

    @Getter
    private static Gson gson = new GsonBuilder()
            .registerTypeHierarchyAdapter(PotionEffect.class, new PotionEffectAdapter())
            .registerTypeHierarchyAdapter(ItemStack.class, new ItemStackAdapter())
            .registerTypeHierarchyAdapter(Location.class, new LocationAdapter())
            .registerTypeHierarchyAdapter(Vector.class, new VectorAdapter())
            .registerTypeAdapter(BlockVector.class, new BlockVectorAdapter())
            .registerTypeHierarchyAdapter(KitType.class, new KitTypeJsonAdapter()) // custom KitType serializer
            .registerTypeAdapter(ChunkSnapshot.class, new ChunkSnapshotAdapter())
            .serializeNulls()
            .create();

    public static Gson plainGson = new GsonBuilder()
            .registerTypeHierarchyAdapter(PotionEffect.class, new PotionEffectAdapter())
            .registerTypeHierarchyAdapter(ItemStack.class, new ItemStackAdapter())
            .registerTypeHierarchyAdapter(Location.class, new LocationAdapter())
            .registerTypeHierarchyAdapter(Vector.class, new VectorAdapter())
            .registerTypeAdapter(BlockVector.class, new BlockVectorAdapter())
            .serializeNulls()
            .create();

    private MongoClient mongoClient;
    @Getter
    private MongoDatabase mongoDatabase;
    @Getter
    private SettingHandler settingHandler;
    @Getter private eu.bcz.micetpvp.preference.PreferenceHandler preferenceHandler;
    @Getter
    private DuelHandler duelHandler;
    @Getter
    private KitHandler kitHandler;
    @Getter
    private LobbyHandler lobbyHandler;
    private ArenaHandler arenaHandler;
    @Getter
    private MatchHandler matchHandler;
    @Getter
    private eu.bcz.micetpvp.match.PostMatchItemController postMatchItemController;
    @Getter
    private PlayerFreezeHandler playerFreezeHandler;
    @Getter
    private PartyHandler partyHandler;
    @Getter
    private QueueHandler queueHandler;
    @Getter
    private RematchHandler rematchHandler;
    @Getter
    private PostMatchInvHandler postMatchInvHandler;
    @Getter
    private eu.bcz.micetpvp.match.history.MatchHistoryService matchHistoryService;
    @Getter
    private eu.bcz.micetpvp.match.wins.MatchWinService matchWinService;
    private StatisticsHandler statisticsHandler;
    public StatisticsHandler getStatisticsHandler() { return statisticsHandler; }
    @Getter
    private FollowHandler followHandler;
    @Getter
    private EloHandler eloHandler;
    @Getter
    private LeaderboardHologramHandler leaderboardHologramHandler;
    @Getter
    private PvPClassHandler pvpClassHandler;
    @Getter
    private TournamentHandler tournamentHandler;
    @Getter
    public Redis redis;
    @Getter
    public CommandHandler commandHandler;
    @Getter
    public VisibilityEngine visibilityEngine;
    @Getter
    public UUIDCache uuidCache;
    @Getter
    private ChatColor dominantColor = ChatColor.GOLD;
    @Getter
    private MicetPvPCache cache = new MicetPvPCache();
    @Getter
    private eu.bcz.micetpvp.util.MessageConfig messageConfig;
    @Getter
    private eu.bcz.micetpvp.tab.TablistHandler tablistHandler;
    private AutomaticRestartHandler automaticRestartHandler;

    @Override
    public void onEnable() {
        instance = this;
        this.messageConfig = new eu.bcz.micetpvp.util.MessageConfig();


        saveDefaultConfig();

        setupRedis();
        setupMongo();

        uuidCache = new RedisUUIDCache();
        uuidCache.load();
        getServer().getPluginManager().registerEvents(uuidCache, this);

        commandHandler = new CommandHandler();
        commandHandler.load();
        commandHandler.registerAll(this);
        commandHandler.registerParameterType(KitType.class, new KitTypeParameterType());

        visibilityEngine = new VisibilityEngine();
        visibilityEngine.load();

        PingAdapter pingAdapter = new PingAdapter();

        ProtocolLibrary.getProtocolManager().addPacketListener(pingAdapter);
        ProtocolLibrary.getProtocolManager().addPacketListener(new InventoryAdapter());

        getServer().getPluginManager().registerEvents(pingAdapter, this);

        new LagCheck().runTaskTimerAsynchronously(this, 100L, 100L);

        for (World world : Bukkit.getWorlds()) {
            world.setGameRuleValue("doDaylightCycle", "false");
            world.setGameRuleValue("doMobSpawning", "false");
            world.setTime(6_000L);
        }

        settingHandler = new SettingHandler();
        preferenceHandler = new eu.bcz.micetpvp.preference.PreferenceHandler();
        duelHandler = new DuelHandler();
        kitHandler = new KitHandler();
        lobbyHandler = new LobbyHandler();
        arenaHandler = new ArenaHandler();
        getServer().getPluginManager().registerEvents(new MatchRequeueListener(), this);

        playerFreezeHandler = new PlayerFreezeHandler(this);
        getServer().getPluginManager().registerEvents(playerFreezeHandler, this);
        matchHandler = new MatchHandler();
        partyHandler = new PartyHandler();
        queueHandler = new QueueHandler();
        rematchHandler = new RematchHandler();
        postMatchItemController = new eu.bcz.micetpvp.match.PostMatchItemController(this);
        getServer().getPluginManager().registerEvents(postMatchItemController, this);
        matchHistoryService = new eu.bcz.micetpvp.match.history.MatchHistoryService(this);
        postMatchInvHandler = new PostMatchInvHandler();
        getServer().getPluginManager().registerEvents(new eu.bcz.micetpvp.listener.FancyInventoryListener(), this);
        followHandler = new FollowHandler();
        eloHandler = new EloHandler();
        leaderboardHologramHandler = new LeaderboardHologramHandler(this);
        leaderboardHologramHandler.enable();
        pvpClassHandler = new PvPClassHandler();
        tournamentHandler = new TournamentHandler();
        getServer().getPluginManager().registerEvents(new eu.bcz.micetpvp.Micet.listener.GlitchFixerListener(this),
                this);

        getServer().getPluginManager().registerEvents(new BasicPreventionListener(), this);
        getServer().getPluginManager().registerEvents(new BowHealthListener(), this);
        getServer().getPluginManager().registerEvents(new NightModeListener(), this);
        getServer().getPluginManager().registerEvents(new PearlCooldownListener(), this);
        getServer().getPluginManager().registerEvents(new RankedMatchQualificationListener(), this);
        getServer().getPluginManager().registerEvents(new TabCompleteListener(), this);
        statisticsHandler = new StatisticsHandler();
        getServer().getPluginManager().registerEvents(statisticsHandler, this);
        getServer().getPluginManager().registerEvents(new EventListeners(), this);

        FrozenScoreboardHandler.setConfiguration(MicetPvPScoreboardConfiguration.create());
        FrozenNametagHandler.registerProvider(new MicetPvPNametagProvider());
        if (Bukkit.getPluginManager().getPlugin("AquaCore") != null) {
            try {
                getServer().getPluginManager().registerEvents(
                        new eu.bcz.micetpvp.nametag.AquaManagedTagNametagListener(), this);
            } catch (LinkageError error) {
                getLogger().warning("AquaCore tag event API is incompatible; immediate nametag refresh is disabled.");
            }
            try {
                getServer().getPluginManager().registerEvents(
                        new eu.bcz.micetpvp.nametag.AquaNameColorListener(), this);
            } catch (LinkageError error) {
                getLogger().warning("AquaCore name color event API is incompatible; immediate /color refresh is disabled.");
            }
        }

        // menu api
        getServer().getPluginManager().registerEvents(new ButtonListeners(), this);

        setupHourEvents();
        automaticRestartHandler = new AutomaticRestartHandler(this);
        automaticRestartHandler.start();

        getServer().getScheduler().runTaskTimerAsynchronously(this, cache, 20L, 20L);

        new Morpheus(this); // qrakn game events
        new EventTask().runTaskTimerAsynchronously(this, 1L, 1L);

        for (GameEvent event : GameEvent.getEvents()) {
            for (Listener listener : event.getListeners()) {
                getServer().getPluginManager().registerEvents(listener, this);
            }
        }

        this.getServer().getMessenger().registerOutgoingPluginChannel(this, "MineralBot");

        eu.bcz.micetpvp.Micet.botduel.BotDuelListener botDuelListener =
                new eu.bcz.micetpvp.Micet.botduel.BotDuelListener();
        botDuelListener.initializeIdentityBridge();
        this.getServer().getMessenger().registerIncomingPluginChannel(this, "MineralBot", botDuelListener);

        eu.bcz.micetpvp.Micet.botduel.BotNavigationTask navigationTask =
                new eu.bcz.micetpvp.Micet.botduel.BotNavigationTask();
        this.getServer().getMessenger().registerIncomingPluginChannel(this, "MineralBot", navigationTask);
        navigationTask.runTaskTimer(this, 1L, 1L);

        // Register Bot Duel Listener
        getServer().getPluginManager().registerEvents(botDuelListener, this);
        getServer().getPluginManager().registerEvents(
                eu.bcz.micetpvp.Micet.botduel.BotLatencyInputListener.getInstance(),
                this
        );
        getServer().getPluginManager().registerEvents(
                eu.bcz.micetpvp.nomisplace.KbInputListener.getInstance(), this);
        eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().startPendingCleanupTask(this);

        matchWinService = new eu.bcz.micetpvp.match.wins.MatchWinService(this);
        getServer().getPluginManager().registerEvents(matchWinService, this);
        matchWinService.initialize();
        try {
            if (Bukkit.getPluginManager().getPlugin("AquaCore") != null && me.activated.core.plugin.AquaCoreAPI.isRegistered()) {
                Class<?> participantType = Class.forName("me.activated.core.api.bot.BotCleanupParticipant",
                        false, me.activated.core.plugin.AquaCoreAPI.class.getClassLoader());
                Class<?> providerType = Class.forName("eu.bcz.micetpvp.match.wins.MicetBotCleanupParticipant",
                        true, getClass().getClassLoader());
                Object provider = providerType.getConstructor(MicetPvP.class).newInstance(this);
                me.activated.core.plugin.AquaCoreAPI.class.getMethod("registerBotCleanupParticipant", participantType)
                        .invoke(me.activated.core.plugin.AquaCoreAPI.INSTANCE, provider);
                getLogger().info("Unified bot cleanup registered with AquaCore; contract=1.0.0");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            getLogger().warning("Unified bot cleanup unavailable: upgrade AquaCore to the matching build. Bot persistence protection remains local.");
        }

        tablistHandler = new eu.bcz.micetpvp.tab.TablistHandler(this);
        tablistHandler.enable();

    }

    @Override
    public void onDisable() {
        if (automaticRestartHandler != null) automaticRestartHandler.stop();
        if (postMatchItemController != null) postMatchItemController.clear();
        if (tablistHandler != null) tablistHandler.shutdown();
        eu.bcz.micetpvp.Micet.botduel.BotIdentityBridge.shutdown();
        try {
            if (me.activated.core.plugin.AquaCoreAPI.isRegistered())
                me.activated.core.plugin.AquaCoreAPI.INSTANCE.unregisterBotCleanupParticipant("MicetPvP");
        } catch (RuntimeException | LinkageError ignored) { }
        if (statisticsHandler != null) statisticsHandler.flush();
        if (matchWinService != null) matchWinService.shutdown();
        if (preferenceHandler != null) preferenceHandler.shutdown();
        eu.bcz.micetpvp.util.FancyPlayerInventory.shutdown();
        if (matchHistoryService != null) matchHistoryService.shutdown();
        for (org.bukkit.entity.Player player : Bukkit.getOnlinePlayers()) {
            player.setMisplaceKit(null);
        }

        if (leaderboardHologramHandler != null) {
            leaderboardHologramHandler.shutdown();
        }

        if (playerFreezeHandler != null) {
            playerFreezeHandler.unfreezeAll();
        }

        eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().revokeAllAntiCheatBypasses();
        eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().stopPendingCleanupTask();

        for (Match match : this.matchHandler.getHostedMatches()) {
            if (match.allowsBuilding())
                match.getArena().restore();
        }

        try {
            arenaHandler.saveSchematics();
        } catch (IOException e) {
            e.printStackTrace();
        }

        for (String playerName : PvPClassHandler.getEquippedKits().keySet()) {
            PvPClassHandler.getEquippedKits().get(playerName).remove(getServer().getPlayerExact(playerName));
        }

        instance = null;
    }

    private void setupHourEvents() {
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
                (new ThreadFactoryBuilder()).setNameFormat("qLib - Hour Event Thread").setDaemon(true).build());
        int minOfHour = Calendar.getInstance().get(12);
        int minToHour = 60 - minOfHour;
        int minToHalfHour = (minToHour >= 30) ? minToHour : (30 - minOfHour);

        executor.scheduleAtFixedRate(() -> Bukkit.getScheduler().runTask(this, () -> {
            Bukkit.getServer().getPluginManager().callEvent(new HourEvent(Date.from(Instant.now()).getHours()));
        }), minToHour, 60L, TimeUnit.MINUTES);

        executor.scheduleAtFixedRate(() -> Bukkit.getScheduler().runTask(this, () -> {
            Date dateNow = Date.from(Instant.now());
            Bukkit.getServer().getPluginManager()
                    .callEvent(new HalfHourEvent(dateNow.getHours(), dateNow.getMinutes()));
        }), minToHalfHour, 30L, TimeUnit.MINUTES);
    }

    private void setupRedis() {
        redis = new Redis();

        RedisCredentials.Builder localBuilder = new RedisCredentials.Builder()
                .host(getConfig().getString("LocalRedis.Host"))
                .port(getConfig().getInt("LocalRedis.Port"));

        if (getConfig().contains("LocalRedis.Password")) {
            localBuilder.password(getConfig().getString("LocalRedis.Password"));
        }

        if (getConfig().contains("LocalRedis.DbId")) {
            localBuilder.dbId(getConfig().getInt("LocalRedis.DbId"));
        }

        RedisCredentials.Builder backboneBuilder = new RedisCredentials.Builder()
                .host(getConfig().getString("BackboneRedis.Host"))
                .port(getConfig().getInt("BackboneRedis.Port"));

        if (getConfig().contains("BackboneRedis.Password")) {
            backboneBuilder.password(getConfig().getString("BackboneRedis.Password"));
        }

        if (getConfig().contains("BackboneRedis.DbId")) {
            backboneBuilder.dbId(getConfig().getInt("BackboneRedis.DbId"));
        }

        redis.load(localBuilder.build(), backboneBuilder.build());
    }

    private void setupMongo() {
        if (getConfig().getBoolean("Mongo.Auth.Enabled")) {
            mongoDatabase = new MongoClient(
                    new ServerAddress(
                            getConfig().getString("Mongo.Host"),
                            getConfig().getInt("Mongo.Port")),
                    MongoCredential.createCredential(
                            getConfig().getString("Mongo.Auth.User"),
                            "admin", getConfig().getString("Mongo.Auth.Pass").toCharArray()),
                    MongoClientOptions.builder().build()).getDatabase("MicetPvP");
        } else {
            mongoDatabase = new MongoClient(getConfig().getString("Mongo.Host"), getConfig().getInt("Mongo.Port"))
                    .getDatabase("MicetPvP");
        }
    }

    // This is here because chunk snapshots are (still) being deserialized, and
    // serialized sometimes.
    private static class ChunkSnapshotAdapter extends TypeAdapter<ChunkSnapshot> {

        @Override
        public ChunkSnapshot read(JsonReader arg0) throws IOException {
            return null;
        }

        @Override
        public void write(JsonWriter arg0, ChunkSnapshot arg1) throws IOException {

        }

    }

    public ArenaHandler getArenaHandler() {
        return arenaHandler;
    }

    public static MicetPvP getInstance() {
        return instance;
    }

    public String getRemoteServerName() {
        if (getConfig().contains("ServerName")) {
            return getConfig().getString("ServerName");
        }
        return "micet"; // Default to 'micet' as per velocity.toml
    }

}
