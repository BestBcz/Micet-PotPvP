package eu.bcz.micetpvp.Micet.botduel;

import gg.mineral.bot.identity.BotUuid;
import eu.bcz.micetpvp.preference.*;
import eu.bcz.micetpvp.setting.repository.MongoSettingRepository;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/** No Bukkit plugin, Aqua API, Mongo or Redis session is initialized in these tests. */
public class BotStorageWithoutServicesTest {
    @Test public void classificationAndSettingsBypassWorkBeforeAnyServicesAreReady() throws Exception {
        UUID uuid=BotUuid.create();
        assertTrue(BotIdentityBridge.queryRegisteredBot(uuid));
        assertFalse(BotIdentityBridge.isReady());
        MongoSettingRepository settings=new MongoSettingRepository();
        assertTrue(settings.loadSettings(uuid).isEmpty());
        settings.saveSettings(uuid,Collections.emptyMap());
    }
    @Test public void botPreferencesAreDefaultsAndNeverReachTheMongoAccessor() throws Exception {
        UUID uuid=BotUuid.create();MongoPreferenceRepository preferences=new MongoPreferenceRepository();
        assertNotNull(preferences.load(uuid));
        preferences.save(uuid,new PlayerPreferences());
    }
}
