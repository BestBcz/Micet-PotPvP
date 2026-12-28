package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotIdentityBridge;
import eu.bcz.micetpvp.Micet.botduel.BotUsernameRules;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.listener.RankedMatchQualificationListener;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.util.MongoUtils;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import redis.clients.jedis.Jedis;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.logging.Level;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MatchWinService implements Listener {
    private final MicetPvP plugin;
    private final ScheduledThreadPoolExecutor worker;
    private final Executor executor;
    private final Predicate<UUID> identities;
    private final BiConsumer<UUID, Boolean> recordWinner;
    private volatile boolean ready, closing;
    private final AtomicBoolean retryQueued = new AtomicBoolean();
    private ScheduledFuture<?> initializationRetry;

    public MatchWinService(MicetPvP plugin) {
        this.plugin = plugin;
        worker = new ScheduledThreadPoolExecutor(1, job -> {
            Thread thread = new Thread(job, "MicetPvP-MatchWins");
            thread.setDaemon(true);
            return thread;
        });
        executor = worker;
        identities = BotIdentityBridge::queryRegisteredBot;
        recordWinner = this::persistWinner;
    }

    // Keeps event handling testable without opening real database connections.
    MatchWinService(Executor executor, Predicate<UUID> identities, BiConsumer<UUID, Boolean> recordWinner) {
        plugin = null; worker = null; this.executor = executor;
        this.identities = identities; this.recordWinner = recordWinner; ready = true;
    }

    public boolean isReady() { return ready; }

    public void submit(String operation, Runnable job) {
        if (closing) return;
        executor.execute(() -> {
            try { job.run(); }
            catch (RuntimeException | LinkageError error) {
                // A scheduled executor captures linkage failures too. Surface missing or incompatible
                // dependencies so a failed startup migration cannot silently keep matches disabled.
                if (plugin == null) throw error;
                plugin.getLogger().log(Level.WARNING, operation + " failed.", error);
            }
        });
    }

    public void initialize() {
        if (ready || closing) return;
        submit("Match win migration", () -> {
            try {
                MatchWinMigration.Report report;
                try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                    report = new MatchWinMigration().run(new MongoMatchWinStore(plugin.getMongoDatabase()),
                            new RedisQualifications(redis), identities);
                }
                plugin.getLogger().info("Match win migration: already-completed=" + report.alreadyCompleted
                        + ", old matches=" + report.matches + ", bot matches=" + report.botMatches
                        + ", malformed matches=" + report.malformedMatches
                        + ", deleted bot statistics=" + report.deletedBotStatistics);
                cleanupConfirmedBots();
                deliver(this::refreshOnlineQualifications);
            } catch (RuntimeException error) { retryInitialization(); throw error; }
        });
    }

    private BotStatisticsCleanup.Report cleanupConfirmedBots() {
        BotStatisticsCleanup.Report report;
        try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
            report = new BotStatisticsCleanup().run(new MongoBotStatisticsCleanupStore(plugin.getMongoDatabase(),
                            bots -> new HistoricalBotStatisticsCleanup(plugin.getMongoDatabase(), auditFolder()).deleteLegacy(bots)),
                    new RedisQualifications(redis), identities);
        }
        plugin.getLogger().info("Confirmed bot statistics cleanup: checked=" + report.checkedPlayers
                + ", bots=" + report.botPlayers + ", removed matches=" + report.removedMatches
                + ", removed playerStatistics=" + report.removedStatistics + ", invalid IDs=" + report.invalidIds);
        return report;
    }

    public void cleanupBots(Consumer<BotStatisticsCleanup.Report> complete, Consumer<String> failed) {
        submit("Confirmed bot statistics cleanup", () -> {
            try {
                BotStatisticsCleanup.Report report = cleanupConfirmedBots();
                deliver(() -> {
                    for (UUID bot : report.bots) updateCache(bot, 0L);
                    complete.accept(report);
                });
            } catch (RuntimeException error) {
                deliver(() -> failed.accept(error.getMessage()));
                throw error;
            }
        });
    }

    public void auditHistoricalBots(Consumer<Document> complete, Consumer<String> failed) {
        Set<String> kits = new LinkedHashSet<>(Arrays.asList("BUILDUHC", "NOMISPLACE", "NODEBUFF"));
        for (KitType kit : KitType.getAllTypes()) kits.add(kit.getId());
        kits.addAll(plugin.getConfig().getStringList("BotStatistics.LegacyKitIds"));
        Set<UUID> excluded = new HashSet<>();
        try {
            for (String uuid : plugin.getConfig().getStringList("BotStatistics.AuditExcludedUuids")) excluded.add(UUID.fromString(uuid));
        } catch (IllegalArgumentException error) { failed.accept("BotStatistics.AuditExcludedUuids 中存在无效 UUID。"); return; }
        Predicate<String> matcher = name -> BotUsernameRules.matchesCurrent(name)
                || kits.stream().anyMatch(kit -> BotUsernameRules.matchesLegacy(name, kit));
        submit("Historical bot statistics audit", () -> {
            try {
                Document report = new HistoricalBotStatisticsCleanup(plugin.getMongoDatabase(), auditFolder())
                        .audit(matcher, identities, excluded);
                deliver(() -> complete.accept(report));
            } catch (RuntimeException error) { deliver(() -> failed.accept(error.getMessage())); throw error; }
        });
    }

    public void showHistoricalBotAudit(String id, int page, Consumer<List<Document>> complete, Consumer<String> failed) {
        submit("Show historical bot statistics audit", () -> {
            try {
                List<Document> entries = new HistoricalBotStatisticsCleanup(plugin.getMongoDatabase(), auditFolder()).show(id, page);
                deliver(() -> complete.accept(entries));
            } catch (RuntimeException error) { deliver(() -> failed.accept(error.getMessage())); throw error; }
        });
    }

    public void applyHistoricalBotAudit(String id, Consumer<Document> complete, Consumer<String> failed) {
        Set<UUID> online = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) online.add(player.getUniqueId());
        submit("Apply historical bot statistics cleanup", () -> {
            try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                Document report = new HistoricalBotStatisticsCleanup(plugin.getMongoDatabase(), auditFolder())
                        .apply(id, new RedisQualifications(redis), online);
                deliver(() -> complete.accept(report));
            } catch (RuntimeException error) { deliver(() -> failed.accept(error.getMessage())); throw error; }
        });
    }

    private java.nio.file.Path auditFolder() { return plugin.getDataFolder().toPath().resolve("bot-statistics-audits"); }

    private void refreshOnlineQualifications() {
        List<UUID> online = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) online.add(player.getUniqueId());
        submit("Refresh ranked qualification", () -> {
            try {
                Map<UUID, Long> counts = new HashMap<>();
                try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                    for (UUID uuid : online) {
                        if (identities.test(uuid)) { counts.put(uuid, 0L); continue; }
                        String value = redis.get(RankedMatchQualificationListener.KEY_PREFIX + uuid);
                        counts.put(uuid, value == null ? 0L : Long.parseLong(value));
                    }
                }
                deliver(() -> {
                    for (Map.Entry<UUID, Long> entry : counts.entrySet()) updateCache(entry.getKey(), entry.getValue());
                    ready = true;
                    plugin.getLogger().info("Match win counters are ready; new matches are enabled.");
                });
            } catch (RuntimeException error) { retryInitialization(); throw error; }
        });
    }

    private synchronized void retryInitialization() {
        if (!closing && worker != null && retryQueued.compareAndSet(false, true)) {
            initializationRetry = worker.schedule(() -> {
                retryQueued.set(false);
                initialize();
            }, 30, TimeUnit.SECONDS);
        }
    }

    public void refreshQualification(UUID uuid) {
        submit("Load ranked qualification " + uuid, () -> {
            long wins = 0L;
            if (!identities.test(uuid)) {
                try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                    String value = redis.get(RankedMatchQualificationListener.KEY_PREFIX + uuid);
                    wins = value == null ? 0L : Long.parseLong(value);
                }
            }
            final long loaded = wins;
            deliver(() -> updateCache(uuid, loaded));
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchEnd(MatchEndEvent event) {
        Match match = event.getMatch();
        if (match.getContext().isTournamentMatch()) return;
        if (!ready || !match.claimWinRecording()) return;
        MatchResultSnapshot result = MatchResultSnapshot.capture(match);
        if (result.winners().isEmpty()) return;
        submit("Record match wins " + match.getHistoryId(), () -> {
            if (result.hasBots(identities)) return;
            for (UUID winner : result.winners()) recordWinner.accept(winner, result.isQualificationWin());
        });
    }

    private void persistWinner(UUID uuid, boolean qualification) {
        eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(uuid, () -> {
        plugin.getMongoDatabase().getCollection(MatchHandler.MONGO_COLLECTION_NAME).updateOne(
                new Document("_id", uuid.toString()), new Document("$inc", new Document("wins", 1L)),
                MongoUtils.UPSERT_OPTIONS);
        if (qualification) {
            long wins;
            try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                wins = redis.incr(RankedMatchQualificationListener.KEY_PREFIX + uuid);
            }
            deliver(() -> updateCache(uuid, wins));
        }
        });
    }

    private void updateCache(UUID uuid, long wins) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) RankedMatchQualificationListener.cacheWins(uuid, wins);
    }

    private void deliver(Runnable callback) {
        if (!closing && plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, callback);
    }

    public void setQualification(UUID uuid, int count, Consumer<Boolean> complete) {
        submit("Set ranked qualification", () -> {
            if (!ready || identities.test(uuid)) {
                deliver(() -> complete.accept(false));
                return;
            }
            try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(uuid, () -> redis.set(RankedMatchQualificationListener.KEY_PREFIX + uuid, Integer.toString(count)));
            }
            deliver(() -> {
                updateCache(uuid, count); complete.accept(true);
            });
        });
    }

    public void shutdown() {
        synchronized (this) {
            closing = true;
            // Cancel only the delayed retry; ordinary queued saves must still drain.
            if (initializationRetry != null) initializationRetry.cancel(false);
        }
        if (worker == null) return;
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) worker.shutdownNow();
        } catch (InterruptedException error) {
            worker.shutdownNow(); Thread.currentThread().interrupt();
        }
    }
}
