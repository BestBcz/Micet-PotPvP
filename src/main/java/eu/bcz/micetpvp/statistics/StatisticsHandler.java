package eu.bcz.micetpvp.statistics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.*;
import java.util.logging.Level;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotIdentityBridge;
import eu.bcz.micetpvp.match.wins.MatchResultSnapshot;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.util.MongoUtils;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import com.google.common.collect.Maps;
import com.mongodb.client.MongoCollection;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import net.minecraft.util.com.google.common.base.Objects;
import net.minecraft.util.com.google.common.collect.ImmutableMap;

public class StatisticsHandler implements Listener {

    private final MongoCollection<Document> COLLECTION;
    private final Map<UUID, Map<String, Map<Statistic, Double>>> statisticsMap;
    private final Predicate<UUID> identities;
    private final Consumer<Runnable> executor;
    private final Function<UUID, String> names;
    private final Supplier<Collection<KitType>> kits;
    private final Consumer<RuntimeException> errors;

    public StatisticsHandler() {
        this(MongoUtils.getCollection("playerStatistics"), BotIdentityBridge::queryRegisteredBot,
                job -> {
                    if (MicetPvP.getInstance().getMatchWinService() != null)
                        MicetPvP.getInstance().getMatchWinService().submit("Player statistics", job);
                }, uuid -> MicetPvP.getInstance().getUuidCache().name(uuid), KitType::getAllTypes,
                error -> MicetPvP.getInstance().getLogger().log(Level.WARNING, "Unable to save player statistics", error));
        Bukkit.getScheduler().runTaskTimer(MicetPvP.getInstance(), this::flush, 30 * 20, 30 * 20);
    }

    StatisticsHandler(MongoCollection<Document> collection, Predicate<UUID> identities,
                      Consumer<Runnable> executor, Function<UUID, String> names,
                      Supplier<Collection<KitType>> kits, Consumer<RuntimeException> errors) {
        COLLECTION = collection; this.identities = identities; this.executor = executor;
        this.names = names; this.kits = kits; this.errors = errors;
        statisticsMap = Maps.newConcurrentMap();
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        loadStatistics(event.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        executor.accept(() -> {
            try { saveNow(uuid); } finally { statisticsMap.remove(uuid); }
        });
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onMatchEnd(MatchTerminateEvent event) {
        Match match = event.getMatch();

        if (match.getContext().isTournamentMatch() || match.getKitType().equals(KitType.teamFight))
            return;

        MatchResultSnapshot result = MatchResultSnapshot.capture(match);
        String kitId = match.getKitType().getId();
        executor.accept(() -> {
            if (result.hasBots(identities)) return;
            for (UUID uuid : result.winners()) incrementNow(uuid, Statistic.WINS, kitId);
            for (UUID uuid : result.losers()) incrementNow(uuid, Statistic.LOSSES, kitId);
        });
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player died = event.getEntity();
        Player killer = died.getKiller();

        Match diedMatch = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(died);

        if (diedMatch == null) {
            return;
        }

        if (diedMatch.getContext().isTournamentMatch() || diedMatch.getKitType().equals(KitType.teamFight)) {
            return;
        }

        MatchResultSnapshot result = MatchResultSnapshot.capture(diedMatch);
        UUID diedUuid = died.getUniqueId();
        UUID killerUuid = killer == null ? null : killer.getUniqueId();
        String kitId = diedMatch.getKitType().getId();
        executor.accept(() -> {
            if (result.hasBots(identities)) return;
            incrementNow(diedUuid, Statistic.DEATHS, kitId);
            if (killerUuid != null && result.participants().contains(killerUuid))
                incrementNow(killerUuid, Statistic.KILLS, kitId);
        });
    }

    public void loadStatistics(UUID uuid) {
        executor.accept(() -> {
            statisticsMap.remove(uuid);
            if (!identities.test(uuid)) loadNow(uuid);
        });
    }

    private void loadNow(UUID uuid) {
        Document document = COLLECTION.find(new Document("_id", uuid.toString())).first();

        if (document == null) {
            document = new Document();
        }

        document.put("lastUsername", names.apply(uuid));

        final Document finalDocument = document;
        Map<String, Map<Statistic, Double>> subStatisticsMap = Maps.newHashMap();

        kits.get().forEach(kitType -> {
            Document subStatisticsDocument = finalDocument.containsKey(kitType.getId())
                    ? finalDocument.get(kitType.getId(), Document.class)
                    : new Document();

            Map<Statistic, Double> statsMap = Maps.newHashMap();
            for (Statistic statistic : Statistic.values()) {
                Number num = subStatisticsDocument.get(statistic.name(), Number.class);
                double value = num != null ? num.doubleValue() : 0D;
                statsMap.put(statistic, value);
            }

            subStatisticsMap.put(kitType.getId(), statsMap);
        });

        if (finalDocument.containsKey("GLOBAL")) {
            Document subStatisticsDocument = finalDocument.containsKey("GLOBAL")
                    ? finalDocument.get("GLOBAL", Document.class)
                    : new Document();

            Map<Statistic, Double> statsMap = Maps.newHashMap();
            for (Statistic statistic : Statistic.values()) {
                Number num = subStatisticsDocument.get(statistic.name(), Number.class);
                double value = num != null ? num.doubleValue() : 0D;
                statsMap.put(statistic, value);
            }

            subStatisticsMap.put("GLOBAL", statsMap);
        } else {
            subStatisticsMap.put("GLOBAL", Maps.newHashMap());
        }

        statisticsMap.put(uuid, subStatisticsMap);
    }

    public void saveStatistics(UUID uuid) {
        executor.accept(() -> saveNow(uuid));
    }

    public void flush() {
        executor.accept(() -> {
            for (UUID uuid : new ArrayList<>(statisticsMap.keySet())) {
                try { saveNow(uuid); } catch (RuntimeException error) { errors.accept(error); }
            }
        });
    }

    private void saveNow(UUID uuid) {
        if (identities.test(uuid)) { statisticsMap.remove(uuid); return; }
        Map<String, Map<Statistic, Double>> subMap = statisticsMap.get(uuid);
        if (subMap == null) {
            return;
        }

        Document toInsert = new Document();
        subMap.entrySet().forEach(entry -> {
            Document typeStats = new Document();
            entry.getValue().entrySet().forEach(subEntry -> {
                typeStats.put(subEntry.getKey().name(), subEntry.getValue());
            });

            toInsert.put(entry.getKey(), typeStats);
        });

        toInsert.put("lastUsername", names.apply(uuid));

        eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(uuid, () -> COLLECTION.updateOne(new Document("_id", uuid.toString()),
                new Document("$set", toInsert), MongoUtils.UPSERT_OPTIONS));
    }

    public void unloadStatistics(UUID uuid) {
        executor.accept(() -> statisticsMap.remove(uuid));
    }

    public void incrementStat(UUID uuid, Statistic statistic, KitType kitType) {
        String kitId = kitType.getId();
        executor.accept(() -> {
            if (!identities.test(uuid)) incrementNow(uuid, statistic, kitId);
        });
    }

    private void incrementNow(UUID uuid, Statistic statistic, String kitId) {
        boolean shouldUpdateWLR = statistic == Statistic.WINS || statistic == Statistic.LOSSES;
        boolean shouldUpdateKDR = statistic == Statistic.KILLS || statistic == Statistic.DEATHS;

        if (!statisticsMap.containsKey(uuid))
            return; // not loaded, so prob offline so it won't save anyway

        incrementEntry(uuid, kitId, statistic);
        incrementEntry(uuid, "GLOBAL", statistic);

        if (shouldUpdateWLR) {
            recalculateWLR(uuid, kitId);
        } else if (shouldUpdateKDR) {
            recalculateKDR(uuid, kitId);
        }
    }

    private void recalculateWLR(UUID uuid, String kitId) {
        double totalWins = getStat(uuid, Statistic.WINS, kitId);
        double totalLosses = getStat(uuid, Statistic.LOSSES, kitId);

        double ratio = totalWins / Math.max(totalLosses, 1);
        statisticsMap.get(uuid).get(kitId).put(Statistic.WLR, ratio);

        totalWins = getStat(uuid, Statistic.WINS, "GLOBAL");
        totalLosses = getStat(uuid, Statistic.LOSSES, "GLOBAL");

        ratio = totalWins / Math.max(totalLosses, 1);
        statisticsMap.get(uuid).get("GLOBAL").put(Statistic.WLR, ratio);
    }

    private void recalculateKDR(UUID uuid, String kitId) {
        double totalKills = getStat(uuid, Statistic.KILLS, kitId);
        double totalDeaths = getStat(uuid, Statistic.DEATHS, kitId);

        double ratio = totalKills / Math.max(totalDeaths, 1);
        statisticsMap.get(uuid).get(kitId).put(Statistic.KDR, ratio);

        totalKills = getStat(uuid, Statistic.KILLS, "GLOBAL");
        totalDeaths = getStat(uuid, Statistic.DEATHS, "GLOBAL");

        ratio = totalKills / Math.max(totalDeaths, 1);
        statisticsMap.get(uuid).get("GLOBAL").put(Statistic.KDR, ratio);
    }

    private void incrementEntry(UUID uuid, String primaryKey, Statistic statistic) {
        Map<Statistic, Double> subMap = statisticsMap.get(uuid).computeIfAbsent(primaryKey, ignored -> Maps.newHashMap());
        subMap.put(statistic, subMap.getOrDefault(statistic, 0D) + 1);
    }

    public double getStat(UUID uuid, Statistic statistic, String kitType) {
        return Objects.firstNonNull(statisticsMap.getOrDefault(uuid, ImmutableMap.of())
                .getOrDefault(kitType, ImmutableMap.of()).get(statistic), 0D);
    }

    static enum Statistic {
        WINS, LOSSES, WLR, KILLS, DEATHS, KDR;
    }

}
