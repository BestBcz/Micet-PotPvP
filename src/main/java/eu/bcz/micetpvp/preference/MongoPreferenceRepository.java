package eu.bcz.micetpvp.preference;

import eu.bcz.micetpvp.util.MongoUtils;
import org.bson.Document;
import java.io.IOException;
import java.util.*;

public final class MongoPreferenceRepository implements PreferenceRepository {
    public static Document encode(PlayerPreferences preferences) {
        List<Document> modes = new ArrayList<>();
        preferences.getMaps().forEach((id, maps) -> modes.add(new Document("kitId", id)
                .append("maps", new ArrayList<>(maps))));
        return new Document("modes", modes).append("hiddenModes", new ArrayList<>(preferences.getHiddenModes()))
                .append("latency", preferences.getLatency()).append("showLatency", preferences.isShowLatency());
    }
    public static PlayerPreferences decode(Document document) {
        if (document == null) return new PlayerPreferences();
        Map<String, Set<String>> modes = new LinkedHashMap<>();
        for (Document mode : (List<Document>) document.getOrDefault("modes", Collections.emptyList()))
            modes.put(mode.getString("kitId"), new LinkedHashSet<>((List<String>) mode.get("maps")));
        return new PlayerPreferences(modes, new LinkedHashSet<>((List<String>) document.getOrDefault("hiddenModes", Collections.emptyList())),
                document.getInteger("latency", 0), document.getBoolean("showLatency", true));
    }
    public PlayerPreferences load(UUID uuid) throws IOException {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(uuid)) return new PlayerPreferences();
        try { return decode(MongoUtils.getCollection("playerPreferences").find(new Document("_id", uuid.toString())).first()); }
        catch (RuntimeException ex) { throw new IOException(ex); }
    }
    public void save(UUID uuid, PlayerPreferences snapshot) throws IOException {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(uuid)) return;
        try { eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(uuid, () -> MongoUtils.getCollection("playerPreferences").updateOne(new Document("_id", uuid.toString()),
                new Document("$set", encode(snapshot)), MongoUtils.UPSERT_OPTIONS)); }
        catch (RuntimeException ex) { throw new IOException(ex); }
    }
}
