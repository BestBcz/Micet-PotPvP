package eu.bcz.micetpvp.match.history;

import gg.mineral.bot.identity.BotUuid;
import org.bson.Document;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class BotHistoryPolicyTest {
    private Document record(UUID... participants) {
        List<String> ids=new ArrayList<>();for(UUID uuid:participants)ids.add(uuid.toString());
        return new Document("participants",ids);
    }
    @Test public void botUuidBlocksOldUnmarkedSnapshotsAfterLogoutAndWithoutAqua() {
        Document bot = record(UUID.randomUUID(),BotUuid.create());
        assertFalse(BotHistoryPolicy.shouldPersist(bot));
        new MatchHistoryRepository(null).save(bot); // No Mongo access is allowed for this record.
    }
    @Test public void creationTimeBotFlagStillBlocksSnapshotsWhoseRuntimeRegistryWasRemoved() {
        assertFalse(BotHistoryPolicy.shouldPersist(record(UUID.randomUUID(),UUID.randomUUID()).append("botMatch",true)));
    }
    @Test public void ordinaryHumanHistoryIsStillPersistent() {
        assertTrue(BotHistoryPolicy.shouldPersist(record(UUID.randomUUID(),UUID.randomUUID())));
    }
}
