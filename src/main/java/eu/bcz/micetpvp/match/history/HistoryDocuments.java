package eu.bcz.micetpvp.match.history;

import org.bson.Document;
import java.util.*;
import java.util.stream.Collectors;

/** Retention and access rules shared by Mongo reads, pending writes and the cache. */
public final class HistoryDocuments {
    private HistoryDocuments() {}

    public static final Comparator<Document> NEWEST_FIRST = Comparator
            .comparing((Document d) -> d.getDate("endedAt")).reversed()
            .thenComparing(d -> d.getString("_id"), Comparator.reverseOrder());

    @SuppressWarnings("unchecked")
    public static List<String> ids(Document document, String field) {
        return (List<String>) document.get(field);
    }

    public static boolean alive(Document document, long now) {
        return document != null && document.getDate("expiresAt").getTime() > now
                && !ids(document, "owners").isEmpty();
    }

    public static boolean canView(Document document, UUID viewer, long now) {
        if (!alive(document, now)) return false;
        String id = viewer.toString();
        // Evicted participants cannot regain access through a spectator grant.
        return ids(document, "participants").contains(id)
                ? ids(document, "owners").contains(id) : ids(document, "spectators").contains(id);
    }

    public static List<Document> recent(Collection<Document> documents, UUID owner, long now) {
        return documents.stream().filter(d -> alive(d, now) && ids(d, "owners").contains(owner.toString()))
                .sorted(NEWEST_FIRST).limit(MatchHistoryRecord.LIMIT).collect(Collectors.toList());
    }

    public static Document withoutOwner(Document source, String owner) {
        Document copy = new Document(source);
        List<String> owners = new ArrayList<>(ids(source, "owners"));
        owners.remove(owner);
        copy.put("owners", owners);
        return copy;
    }

    public static void trim(Map<String, Document> documents, long now) {
        documents.values().removeIf(d -> !alive(d, now));
        List<Document> sorted = new ArrayList<>(documents.values());
        sorted.sort(NEWEST_FIRST);
        Map<String, Integer> counts = new HashMap<>();
        for (Document document : sorted) {
            Document retained = document;
            for (String owner : ids(document, "owners")) {
                int count = counts.getOrDefault(owner, 0);
                counts.put(owner, count + 1);
                if (count >= MatchHistoryRecord.LIMIT) retained = withoutOwner(retained, owner);
            }
            documents.put(document.getString("_id"), retained);
        }
        documents.values().removeIf(d -> !alive(d, now));
    }
}
