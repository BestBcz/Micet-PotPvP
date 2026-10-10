package eu.bcz.micetpvp.setting.repository;

import com.google.common.collect.ImmutableMap;
import com.mongodb.MongoException;
import com.mongodb.client.MongoCollection;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.util.MongoUtils;
import org.bson.Document;

import java.io.IOException;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MongoSettingRepository implements SettingRepository {

    private static final String MONGO_COLLECTION_NAME = "playerSettings";
    private static final String MIGRATION_COLLECTION_NAME = "micetPvPMigrations";
    private static final String TOURNAMENT_MESSAGES_DEFAULT_OFF_MIGRATION =
            "tournament-messages-default-off-v1";

    /**
     * Disables both tournament message settings for records created before their
     * defaults changed to false. The migration marker prevents later restarts from
     * overwriting choices players make after this migration has run.
     *
     * @return number of existing player setting records covered, or -1 if this
     *         migration was already completed
     */
    public long migrateTournamentMessagesDefaultOff() throws IOException {
        MongoCollection<Document> migrationsCollection = MongoUtils.getCollection(MIGRATION_COLLECTION_NAME);

        try {
            Document migrationQuery = new Document("_id", TOURNAMENT_MESSAGES_DEFAULT_OFF_MIGRATION);
            Document existingMigration = migrationsCollection.find(migrationQuery).first();

            if (existingMigration != null && Boolean.TRUE.equals(existingMigration.getBoolean("completed"))) {
                return -1L;
            }

            Document tournamentSettings = new Document(
                    "settings." + Setting.SEE_TOURNAMENT_JOIN_MESSAGE.name(), false)
                    .append("settings." + Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES.name(), false);

            long matchedCount = MongoUtils.getCollection(MONGO_COLLECTION_NAME)
                    .updateMany(new Document(), new Document("$set", tournamentSettings))
                    .getMatchedCount();

            Document completedMigration = new Document("$set", new Document("completed", true)
                    .append("completedAt", new Date()));
            migrationsCollection.updateOne(migrationQuery, completedMigration, MongoUtils.UPSERT_OPTIONS);

            return matchedCount;
        } catch (MongoException ex) {
            throw new IOException(ex);
        }
    }

    @Override
    public Map<Setting, Boolean> loadSettings(UUID playerUuid) throws IOException {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(playerUuid)) return ImmutableMap.of();
        MongoCollection<Document> settingsCollection = MongoUtils.getCollection(MONGO_COLLECTION_NAME);
        Document settingsDocument;

        try {
            settingsDocument = settingsCollection.find(buildQuery(playerUuid)).first();
        } catch (MongoException ex) {
            throw new IOException(ex);
        }

        // no settings is okay, just return an empty map
        if (settingsDocument == null) {
            return ImmutableMap.of();
        }

        Document rawSettings = settingsDocument.get("settings", Document.class);
        Map<Setting, Boolean> parsedSettings = new HashMap<>();

        rawSettings.forEach((rawSetting, value) -> {
            try {
                parsedSettings.put(Setting.valueOf(rawSetting), (Boolean) value);
            } catch (Exception ex) {
                MicetPvP.getInstance().getLogger().info("Failed to load setting " + rawSetting + " (value=" + value + ") for " + playerUuid + ".");
            }
        });

        return ImmutableMap.copyOf(parsedSettings);
    }

    @Override
    public void saveSettings(UUID playerUuid, Map<Setting, Boolean> settings) throws IOException {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(playerUuid)) return;
        MongoCollection<Document> settingsCollection = MongoUtils.getCollection(MONGO_COLLECTION_NAME);
        Document settingsDocument = new Document();

        settings.forEach((setting, value) -> {
            settingsDocument.put(setting.name(), value);
        });

        Document update = new Document("$set", new Document("settings", settingsDocument));

        try {
            eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(playerUuid, () ->
                    settingsCollection.updateOne(buildQuery(playerUuid), update, MongoUtils.UPSERT_OPTIONS));
        } catch (MongoException ex) {
            throw new IOException(ex);
        }
    }

    private Document buildQuery(UUID playerUuid) {
        return new Document("_id", playerUuid.toString());
    }

}
