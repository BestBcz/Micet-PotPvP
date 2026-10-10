package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import org.bson.Document;
import java.util.*;

/** Checked both when enqueuing and at the final repository write. */
public final class BotHistoryPolicy {
    private BotHistoryPolicy() { }
    public static Set<UUID> participants(Document document) {
        Set<UUID> result = new LinkedHashSet<>();
        for (String uuid : HistoryDocuments.ids(document, "participants")) result.add(UUID.fromString(uuid));
        return result;
    }
    public static boolean shouldPersist(Document document) {
        return !document.getBoolean("botMatch", false) && !BotStoragePolicy.hasBots(participants(document));
    }
}
