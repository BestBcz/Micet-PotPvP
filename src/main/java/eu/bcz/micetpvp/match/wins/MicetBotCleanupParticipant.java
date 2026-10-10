package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.Micet.botduel.BotUsernameRules;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.listener.RankedMatchQualificationListener;
import me.activated.core.api.bot.*;
import com.mongodb.client.*;
import org.bson.Document;
import org.bson.json.*;
import org.bukkit.Bukkit;
import redis.clients.jedis.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.function.Consumer;

/** Only selectors and fingerprints leave this plugin; originals never enter review files. */
public final class MicetBotCleanupParticipant implements BotCleanupParticipant {
    private static final String UUID_CACHE = "Cubed:UUIDCache";
    private static final String TOKENS = "MicetPvP:statsResetToken:";
    private static final List<String> PERSONAL = Arrays.asList("matches", "playerStatistics", "playerSettings", "playerPreferences", "playerKits");
    private static final JsonWriterSettings JSON = JsonWriterSettings.builder().outputMode(JsonMode.EXTENDED).build();
    private final MicetPvP plugin;
    public MicetBotCleanupParticipant(MicetPvP plugin) { this.plugin = plugin; }
    public String id() { return "MicetPvP"; }
    private void running() { if (!plugin.isEnabled()) throw new IllegalStateException("MicetPvP is stopping"); }
    public Set<String> legacyKitIds() {
        Set<String> result = new LinkedHashSet<>(plugin.getConfig().getStringList("BotStatistics.LegacyKitIds"));
        for (KitType kit : KitType.getAllTypes()) result.add(kit.getId());
        return result;
    }
    public Set<UUID> excludedUuids() {
        Set<UUID> result = new HashSet<>();
        for (String raw : plugin.getConfig().getStringList("BotStatistics.AuditExcludedUuids")) result.add(UUID.fromString(raw));
        return result;
    }
    public void collectEvidence(Set<String> kits, Consumer<BotCleanupEvidence> visitor) {
        running();
        for (String collection : PERSONAL) scan(collection, row -> evidence(row.get("_id"), row.get("lastUsername"), collection, kits, visitor));
        scan("elo", row -> {
            List<?> players = row.get("players", List.class);
            if (players != null) for (Object uuid : players) evidence(uuid, players.size() == 1 ? row.get("lastUsername") : null, "elo", kits, visitor);
        });
        scan(MongoMatchWinStore.LEGACY, row -> {
            Set<String> participants = new LinkedHashSet<>();
            Object teams = row.get("teams");
            if (teams instanceof List) for (Object team : (List<?>) teams) {
                if (!(team instanceof Map)) continue;
                Object members = ((Map<?, ?>) team).get("allMembers");
                if (members instanceof List) for (Object member : (List<?>) members) if (member instanceof String) participants.add((String) member);
            }
            snapshots(participants, row.get("postMatchPlayers"), "legacy", kits, visitor);
        });
        scan("matchHistory", row -> {
            Set<String> participants = new LinkedHashSet<>();
            Object raw = row.get("participants");
            if (raw instanceof List) for (Object member : (List<?>) raw) if (member instanceof String) participants.add((String) member);
            Object players = null;
            try { players = Document.parse(row.getString("payload")).get("players"); }
            catch (RuntimeException malformed) { /* IDs can still prove reserved UUIDs; malformed payloads are not name evidence. */ }
            snapshots(participants, players, "history", kits, visitor);
        });
        try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
            String cursor = "0";
            do {
                ScanResult<Map.Entry<String, String>> page = redis.hscan(UUID_CACHE, cursor, new ScanParams().count(500));
                for (Map.Entry<String, String> row : page.getResult()) evidence(row.getKey(), row.getValue(), "uuid-cache", kits, visitor);
                cursor = page.getStringCursor();
            } while (!"0".equals(cursor));
            for (UUID uuid : new RedisQualifications(redis).players()) evidence(uuid.toString(), null, "qualification", kits, visitor);
        }
        try (Jedis redis = plugin.redis.getBackboneJedisPool().getResource()) {
            String cursor = "0";
            do {
                ScanResult<String> page = redis.scan(cursor, new ScanParams().match(TOKENS + "*").count(500));
                for (String key : page.getResult()) evidence(key.substring(TOKENS.length()), null, "reset-token", kits, visitor);
                cursor = page.getStringCursor();
            } while (!"0".equals(cursor));
        }
    }
    private void scan(String collection, Consumer<Document> visitor) {
        try (MongoCursor<Document> cursor = plugin.getMongoDatabase().getCollection(collection).find().batchSize(100).iterator()) {
            while (cursor.hasNext()) { running(); visitor.accept(cursor.next()); }
        }
    }
    private void snapshots(Set<String> participants, Object raw, String source, Set<String> kits, Consumer<BotCleanupEvidence> visitor) {
        Map<?, ?> players = raw instanceof Map ? (Map<?, ?>) raw : Collections.emptyMap();
        for (String uuid : participants) {
            Object player = players.get(uuid);
            Object name = player instanceof Map ? ((Map<?, ?>) player).get("lastUsername") : null;
            evidence(uuid, name, source, kits, visitor);
        }
    }
    private void evidence(Object rawUuid, Object rawName, String source, Set<String> kits, Consumer<BotCleanupEvidence> visitor) {
        if (!(rawUuid instanceof String)) return;
        UUID uuid;
        try { uuid = UUID.fromString((String) rawUuid); } catch (IllegalArgumentException malformed) { return; }
        String name = rawName instanceof String ? (String) rawName : null;
        boolean matches = name != null && (BotUsernameRules.matchesCurrent(name)
                || kits.stream().anyMatch(kit -> BotUsernameRules.matchesLegacy(name, kit)));
        // Historical offline UUIDs must actually belong to the observed name.
        if (matches && uuid.version() != 4 && !gg.mineral.bot.identity.BotUuid.isBot(uuid)
                && !uuid.equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)))) matches = false;
        visitor.accept(new BotCleanupEvidence(uuid, name, "MicetPvP:" + source, matches, name != null && !matches, false));
    }
    private Map<String, Item> items(UUID uuid) {
        running();
        Map<String, Item> rows = new LinkedHashMap<>();
        for (String collection : PERSONAL) collect(rows, collection, new Document("_id", uuid.toString()));
        collect(rows, "elo", new Document("players", uuid.toString()));
        collect(rows, "matchHistory", new Document("participants", uuid.toString()));
        collect(rows, MongoMatchWinStore.LEGACY, new Document("teams.allMembers", uuid.toString()));
        try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
            String name = redis.hget(UUID_CACHE, uuid.toString());
            if (name != null) rows.put("redis:uuid-cache", new Item(null, null, name));
            String wins = redis.get(RankedMatchQualificationListener.KEY_PREFIX + uuid);
            if (wins != null) rows.put("redis:qualification", new Item(null, null, wins));
        }
        try (Jedis redis = plugin.redis.getBackboneJedisPool().getResource()) {
            String tokens = redis.get(TOKENS + uuid);
            if (tokens != null) rows.put("redis:reset-token", new Item(null, null, tokens));
        }
        return rows;
    }
    private void collect(Map<String, Item> rows, String collection, Document query) {
        try (MongoCursor<Document> cursor = plugin.getMongoDatabase().getCollection(collection).find(query).batchSize(100).iterator()) {
            while (cursor.hasNext()) {
                running();
                Document row = cursor.next();
                String selector = collection + ":" + new Document("id", row.get("_id")).toJson(JSON);
                rows.put(selector, new Item(collection, row, null));
            }
        }
    }
    public Map<String, String> snapshot(UUID uuid) { return fingerprints(items(uuid)); }
    private Map<String, String> fingerprints(Map<String, Item> items) {
        Map<String, String> result = new LinkedHashMap<>();
        items.forEach((key, item) -> result.put(key, hash(item.document == null ? item.raw : item.document.toJson(JSON))));
        return result;
    }
    public void deleteReviewed(UUID uuid, Map<String, String> approved) {
        Map<String, Item> current = items(uuid);
        for (Map.Entry<String, String> row : fingerprints(current).entrySet())
            if (!Objects.equals(approved.get(row.getKey()), row.getValue())) throw new IllegalStateException("Micet data changed: " + uuid);
        for (Map.Entry<String, Item> entry : current.entrySet()) {
            running();
            Item item = entry.getValue();
            if (item.document != null) {
                Document exact = new Document("_id", item.document.get("_id")).append("$expr", new Document("$eq",
                        Arrays.asList("$$ROOT", new Document("$literal", item.document))));
                if (plugin.getMongoDatabase().getCollection(item.collection).deleteOne(exact).getDeletedCount() != 1)
                    throw new IllegalStateException("Micet record changed during deletion: " + uuid);
            } else if ("redis:reset-token".equals(entry.getKey())) {
                try (Jedis redis = plugin.redis.getBackboneJedisPool().getResource()) { deleteKey(redis, TOKENS + uuid, item.raw); }
            } else try (Jedis redis = plugin.redis.getLocalJedisPool().getResource()) {
                if ("redis:qualification".equals(entry.getKey())) deleteKey(redis, RankedMatchQualificationListener.KEY_PREFIX + uuid, item.raw);
                else {
                    Object result = redis.eval("local v=redis.call('HGET',KEYS[1],ARGV[1]); if not v then return 1 end; if v==ARGV[2] then redis.call('HDEL',KEYS[1],ARGV[1]); return 1 end; return 0", Collections.singletonList(UUID_CACHE), Arrays.asList(uuid.toString(), item.raw));
                    if (!Long.valueOf(1L).equals(result)) throw new IllegalStateException("UUID cache changed during deletion");
                }
            }
        }
    }
    private void deleteKey(Jedis redis, String key, String raw) {
        Object result = redis.eval("local v=redis.call('GET',KEYS[1]); if not v then return 1 end; if v==ARGV[1] then redis.call('DEL',KEYS[1]); return 1 end; return 0", Collections.singletonList(key), Collections.singletonList(raw));
        if (!Long.valueOf(1L).equals(result)) throw new IllegalStateException("Redis key changed during deletion");
    }
    public void coordinate(UUID uuid, Runnable action) { BotStoragePolicy.coordinate(uuid, action); }
    public void quarantine(UUID uuid) {
        BotStoragePolicy.quarantine(uuid);
        plugin.getUuidCache().forget(uuid);
        if (plugin.getMatchHistoryService() != null) plugin.getMatchHistoryService().removeBotRecords(uuid);
        if (plugin.getStatisticsHandler() != null) plugin.getStatisticsHandler().unloadStatistics(uuid);
        if (plugin.getEloHandler() != null) plugin.getEloHandler().unloadBot(uuid);
    }
    public boolean online(UUID uuid) { return Bukkit.getPlayer(uuid) != null && Bukkit.getPlayer(uuid).isOnline(); }
    private static String hash(String raw) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : bytes) result.append(String.format(Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static final class Item {
        final String collection, raw;
        final Document document;
        Item(String collection, Document document, String raw) { this.collection=collection; this.document=document; this.raw=raw; }
    }
}
