package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.BukkitTestSupport;
import org.bson.Document;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.junit.Test;
import java.lang.reflect.Method;
import java.util.*;
import static org.mockito.Mockito.*;

public class MatchHistoryServiceTest {
    private final UUID viewerId = UUID.randomUUID();
    private final UUID opponentId = UUID.randomUUID();

    private Document record(int id, long endedAt) {
        return new Document("_id", new UUID(0, id).toString())
                .append("endedAt", new Date(endedAt))
                .append("expiresAt", new Date(endedAt + MatchHistoryRecord.RETENTION_MILLIS))
                .append("owners", Arrays.asList(viewerId.toString(), opponentId.toString()))
                .append("participants", Arrays.asList(viewerId.toString(), opponentId.toString()))
                .append("spectators", Collections.emptyList());
    }

    private void assertUnavailable(Document stale, Map<String, Document> cache) throws Exception {
        // The callback needs no executor or database. A missing payload also ensures
        // an obsolete grant is rejected before any snapshot decoding/menu opening.
        MatchHistoryService service = BukkitTestSupport.allocate(MatchHistoryService.class);
        BukkitTestSupport.field(service, MatchHistoryService.class, "lock", new Object());
        BukkitTestSupport.field(service, MatchHistoryService.class, "cache", cache);
        BukkitTestSupport.field(service, MatchHistoryService.class, "pending", new LinkedHashMap<String, Document>());
        Player viewer = mock(Player.class);
        when(viewer.getUniqueId()).thenReturn(viewerId);
        Method display = MatchHistoryService.class.getDeclaredMethod("showRecord", Player.class, Document.class, UUID.class);
        display.setAccessible(true);
        display.invoke(service, viewer, stale, viewerId);
        verify(viewer).sendMessage(ChatColor.RED + "比赛记录已过期或已被移除。");
    }

    @Test public void completedLookupCannotRestoreAnOwnerEvictedBeforeItsCallback() throws Exception {
        Document stale = record(1, System.currentTimeMillis() - 1000);
        Map<String, Document> cache = new LinkedHashMap<>();
        cache.put(stale.getString("_id"), HistoryDocuments.withoutOwner(stale, viewerId.toString()));
        assertUnavailable(stale, cache);
    }

    @Test public void completedLookupIsTrimmedAgainstMatchesFinishedBeforeItsCallback() throws Exception {
        long endedAt = System.currentTimeMillis() - 1000;
        Document stale = record(1, endedAt);
        Map<String, Document> cache = new LinkedHashMap<>();
        for (int i = 2; i <= 28; i++) {
            Document newer = record(i, endedAt + i);
            cache.put(newer.getString("_id"), newer);
        }
        assertUnavailable(stale, cache);
    }
}
