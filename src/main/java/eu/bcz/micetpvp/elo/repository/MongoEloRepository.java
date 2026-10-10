package eu.bcz.micetpvp.elo.repository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.util.MongoUtils;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import com.google.common.collect.ImmutableMap;
import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Sorts;
import org.bukkit.plugin.Plugin;

import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import net.minecraft.util.com.google.common.collect.ImmutableSet;

public final class MongoEloRepository implements EloRepository {
    
    private static final String MONGO_COLLECTION_NAME = "elo";

    /**
     * Fully-built immutable snapshot. Mongo refreshes it asynchronously while
     * menus and holograms read it from the server thread.
     */
    private static volatile Map<String, Map<String, Integer>> cachedFormattedElo = Collections.emptyMap();
    private static MongoEloRepository instance;
    private volatile boolean aquaCoreWarningShown;

    private static final String MANAGED_TAG_SOURCE = "micet-global-elo";
    private static final String MANAGED_TAG_NAME = "top";

    public MongoEloRepository() {
        instance = this;
        MongoUtils.getCollection(MONGO_COLLECTION_NAME).createIndex(new Document("players", 1));

        Bukkit.getScheduler().runTaskTimerAsynchronously(MicetPvP.getInstance(), this::refreshFormattedElo, 1L, 5L * 30L);
    }
    
    @Override
    public Map<KitType, Integer> loadElo(Set<UUID> playerUuids) throws IOException {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.hasBots(playerUuids)) return ImmutableMap.of();
        MongoCollection<Document> partyEloCollection = MongoUtils.getCollection(MONGO_COLLECTION_NAME);
        Set<String> playerUuidStrings = playerUuids.stream().map(u -> u.toString()).collect(Collectors.toSet());
        
        try {
            Document eloDocument = partyEloCollection.find(new Document("players", playerUuidStrings)).first();
            
            if (eloDocument == null) {
                return ImmutableMap.of();
            }

            Map<KitType, Integer> parsedElo = new HashMap<>();            
            final Document finalEloDocument = eloDocument;
            
            KitType.getAllTypes().forEach((kitType) -> {
                Integer elo = finalEloDocument.getInteger(kitType.getId());
                if (elo != null) {
                    parsedElo.put(kitType, elo);
                } else {
                    parsedElo.put(kitType, EloHandler.DEFAULT_ELO);
                }
            });
            
            return ImmutableMap.copyOf(parsedElo);
        } catch (MongoException ex) {
            throw new IOException(ex);
        }
    }
    
    @Override
    public void saveElo(Set<UUID> playerUuids, Map<KitType, Integer> elo) throws IOException {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.hasBots(playerUuids)) return;
        Document document = new Document();
        elo.forEach((kit, value) -> document.put(kit.getId(), value));
        int[] wrapper = new int[2];

        KitType.getAllTypes().forEach(kitType -> {
            document.putIfAbsent(kitType.getId(), EloHandler.DEFAULT_ELO);
        });

        KitType.getAllTypes().stream().filter(kitType -> kitType.isSupportsRanked()).forEach(kitType -> {
            wrapper[0] = wrapper[0] + 1;
            wrapper[1] = wrapper[1] + elo.getOrDefault(kitType, EloHandler.DEFAULT_ELO);
        });

        document.put("GLOBAL", wrapper[1] / wrapper[0]);
        if (playerUuids.size() == 1) {
            document.put("lastUsername", MicetPvP.getInstance().getUuidCache().name(playerUuids.iterator().next()));
        }

        try {
            eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(playerUuids, () -> MongoUtils.getCollection(MONGO_COLLECTION_NAME).updateOne(
                    new Document("players", playerUuids.stream().map(UUID::toString).collect(Collectors.toSet())),
                    new Document("$set", document), MongoUtils.UPSERT_OPTIONS));
        } catch (MongoException ex) {
            throw new IOException(ex);
        }
    }

    @Command(names = { "recalcGlobalElo" }, permission = "op")
    public static void recalcGlobalElo(Player sender) {
        List<Document> documents = MongoUtils.getCollection(MONGO_COLLECTION_NAME).find().into(new ArrayList<Document>());
        sender.sendMessage(ChatColor.GREEN + "Recalculating " + documents.size() + " players global elo...");
        final int[] wrapper = new int[2];
        documents.forEach(document -> {
            try {
                UUID uuid = UUID.fromString((String) document.get("players", ArrayList.class).get(0));
                instance.saveElo(ImmutableSet.of(uuid), instance.loadElo(ImmutableSet.of(uuid)));
                wrapper[0]++;
                if (wrapper[0] % 100 == 0) {
                    sender.sendMessage(ChatColor.GREEN + "Finished " + wrapper[0] + " out of " + documents.size() +" players...");
                }
            } catch (Exception e) {
                e.printStackTrace();
                wrapper[1]++;
            }
        });
    }

    @Override
    public Map<String, Integer> topElo(KitType type) throws IOException {
        return cachedFormattedElo.getOrDefault(type == null ? "GLOBAL" : type.getId(), ImmutableMap.of());
    }

    private void refreshFormattedElo() {
        try {
            Map<String, Map<String, Integer>> refreshedElo = new HashMap<>();

            for (KitType type : KitType.getAllTypes()) {
                if (!type.isSupportsRanked()) {
                    continue;
                }
                refreshedElo.put(type.getId(), toFormattedMap(loadTopEntries(type.getId())));
            }

            List<LeaderboardEntry> globalEntries = loadTopEntries("GLOBAL");
            refreshedElo.put("GLOBAL", toFormattedMap(globalEntries));

            // Publish both consumers from the same successfully-built snapshot.
            cachedFormattedElo = Collections.unmodifiableMap(refreshedElo);
            publishGlobalTop3(globalEntries);
        } catch (Exception exception) {
            MicetPvP.getInstance().getLogger().warning(
                    "Could not refresh ELO leaderboard; keeping the previous leaderboard and Top3 tag snapshot.");
            exception.printStackTrace();
        }
    }

    public void mapTop10(String kitTypeName, Map<String, Integer> toInsert) {
        toInsert.putAll(toFormattedMap(loadTopEntries(kitTypeName)));
    }

    private List<LeaderboardEntry> loadTopEntries(String eloField) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        try (com.mongodb.client.MongoCursor<Document> cursor = MongoUtils.getCollection(MONGO_COLLECTION_NAME).find()
                .sort(Sorts.orderBy(Sorts.descending(eloField), Sorts.ascending("_id"))).iterator()) {
        while (cursor.hasNext() && entries.size() < 10) {
            Document document = cursor.next();
            List players = document.get("players", ArrayList.class);
            if (players == null || players.isEmpty()) {
                continue;
            }
            if (players.stream().anyMatch(raw -> eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(UUID.fromString(String.valueOf(raw))))) continue;
            UUID uuid = UUID.fromString(String.valueOf(players.get(0)));
            Object eloNumber = document.get(eloField);
            int elo = eloNumber instanceof Number ? ((Number) eloNumber).intValue() : EloHandler.DEFAULT_ELO;
            String playerName = document.getString("lastUsername");
            if (playerName == null || playerName.trim().isEmpty()) {
                playerName = MicetPvP.getInstance().getUuidCache().name(uuid);
            }
            if (playerName == null || playerName.trim().isEmpty()) {
                playerName = uuid.toString();
            }
            entries.add(new LeaderboardEntry(uuid, playerName,
                    PatchedPlayerUtils.getFormattedName(uuid), elo));
            if (entries.size() == 10) break;
        }
        }
        return entries;
    }

    private Map<String, Integer> toFormattedMap(List<LeaderboardEntry> entries) {
        Map<String, Integer> formatted = new LinkedHashMap<>();
        for (LeaderboardEntry entry : entries) {
            formatted.put(entry.formattedName, entry.elo);
        }
        return Collections.unmodifiableMap(formatted);
    }

    private void publishGlobalTop3(List<LeaderboardEntry> globalEntries) {
        try {
            Plugin aquaCore = Bukkit.getPluginManager().getPlugin("AquaCore");
            if (aquaCore == null || !aquaCore.isEnabled()
                    || !me.activated.core.plugin.AquaCoreAPI.isRegistered()) {
                warnAquaCore("AquaCore is unavailable; Global Top3 tag synchronization is disabled.");
                return;
            }

            Map<UUID, String> top3 = new LinkedHashMap<>();
            for (int i = 0; i < Math.min(3, globalEntries.size()); i++) {
                LeaderboardEntry entry = globalEntries.get(i);
                top3.put(entry.uuid, entry.playerName);
            }
            me.activated.core.plugin.AquaCoreAPI.INSTANCE.publishManagedTagSnapshot(
                    MANAGED_TAG_SOURCE, MANAGED_TAG_NAME, top3);
            aquaCoreWarningShown = false;
        } catch (LinkageError | RuntimeException exception) {
            warnAquaCore("AquaCore managed-tag API is incompatible; Global Top3 tag synchronization is disabled: "
                    + exception.getMessage());
        }
    }

    private void warnAquaCore(String message) {
        if (!aquaCoreWarningShown) {
            MicetPvP.getInstance().getLogger().warning(message);
            aquaCoreWarningShown = true;
        }
    }

    private static final class LeaderboardEntry {
        private final UUID uuid;
        private final String playerName;
        private final String formattedName;
        private final int elo;

        private LeaderboardEntry(UUID uuid, String playerName, String formattedName, int elo) {
            this.uuid = uuid;
            this.playerName = playerName;
            this.formattedName = formattedName;
            this.elo = elo;
        }
    }
}
