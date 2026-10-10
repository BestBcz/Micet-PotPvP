package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Names produce a review list for one-time deletion; no historical identity registry is created. */
public final class HistoricalBotStatisticsAudit {
    public enum Result { CLEANED, CHANGED }
    public interface Store {
        Document find(BotStatisticsCleanup.Source source, UUID uuid);
        boolean deletionStarted(UUID uuid);
        /** Durably record approval to start deletion before changing any source. */
        void beginDeletion(UUID uuid);
        void deleteSnapshot(BotStatisticsCleanup.Source source, UUID uuid, Document original);
    }

    public static Map<UUID, Set<String>> names(Stream<Document> statistics, Stream<Document> legacy) {
        Map<UUID, Set<String>> names = new LinkedHashMap<>();
        try (Stream<Document> statisticsRows = statistics; Stream<Document> legacyRows = legacy) {
            statisticsRows.forEach(row -> add(names, row.get("_id"), row.get("lastUsername")));
            legacyRows.forEach(row -> {
                Set<String> participants = new HashSet<>();
                Object teams = row.get("teams");
                if (teams instanceof List) for (Object team : (List<?>) teams) {
                    if (!(team instanceof Map)) continue;
                    Object members = ((Map<?, ?>) team).get("allMembers");
                    if (members instanceof List) for (Object member : (List<?>) members)
                        if (member instanceof String) participants.add((String) member);
                }
                Object snapshots = row.get("postMatchPlayers");
                if (!(snapshots instanceof Map)) return;
                ((Map<?, ?>) snapshots).forEach((uuid, snapshot) -> {
                    if (participants.contains(uuid) && snapshot instanceof Map)
                        add(names, uuid, ((Map<?, ?>) snapshot).get("lastUsername"));
                });
            });
        }
        return names;
    }

    private static void add(Map<UUID, Set<String>> names, Object rawUuid, Object rawName) {
        if (!(rawUuid instanceof String) || !(rawName instanceof String) || ((String) rawName).isEmpty()) return;
        try {
            UUID uuid = UUID.fromString((String) rawUuid);
            names.computeIfAbsent(uuid, ignored -> new LinkedHashSet<>()).add((String) rawName);
        } catch (IllegalArgumentException invalidUuid) { /* Keep unparseable source rows untouched. */ }
    }

    public static boolean candidate(Set<String> names, Predicate<String> matcher) {
        return !names.isEmpty() && names.stream().allMatch(matcher);
    }

    public static Result apply(Document entry, Store store) {
        UUID uuid = UUID.fromString(entry.getString("uuid"));
        Map<BotStatisticsCleanup.Source, Document> current = new EnumMap<>(BotStatisticsCleanup.Source.class);
        for (BotStatisticsCleanup.Source source : BotStatisticsCleanup.Source.values()) {
            Document fingerprints = entry.get("fingerprints", Document.class);
            // Older review plans contained snapshots; they remain readable without creating backups.
            String fingerprint = fingerprints == null ? BotStatisticsAuditFiles.fingerprint(entry.get(source.collection, Document.class))
                    : fingerprints.getString(source.collection);
            Document now = store.find(source, uuid);
            if (!Objects.equals(fingerprint, BotStatisticsAuditFiles.fingerprint(now))
                    && !(now == null && fingerprint != null && store.deletionStarted(uuid))) return Result.CHANGED;
            current.put(source, now);
        }
        store.beginDeletion(uuid);
        for (Map.Entry<BotStatisticsCleanup.Source, Document> item : current.entrySet())
            if (item.getValue() != null) store.deleteSnapshot(item.getKey(), uuid, item.getValue());
        return Result.CLEANED;
    }
}
