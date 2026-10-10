package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.elo.EloCalculator;
import eu.bcz.micetpvp.elo.listener.EloUpdateListener;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.postmatchinv.listener.PostMatchInvGeneralListener;
import org.bson.Document;
import org.bukkit.event.EventHandler;
import org.junit.Test;
import java.util.*;
import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;

public class MatchHistoryRecordTest {
    @Test public void payloadStoresActualMapAndCompleteTeamEloChange() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
        Match match = match(kit(), MatchContext.GENERIC, true, 1, Arrays.asList(a, b), Arrays.asList(c, d));
        Arena arena = new Arena(); set(arena, "schematic", "actual-used-map"); set(match, "arena", arena);
        EloCalculator.Result change = new EloCalculator(32, 1, 32, 1, 32).calculate(1500, 1400);
        match.setEloChange(change);
        MatchHistoryRecord record = new MatchHistoryRecord(match);
        Document payload = Document.parse(MicetPvP.getGson().toJson(record));
        assertEquals("actual-used-map", payload.getString("mapName"));
        assertEquals(1, payload.getInteger("winnerTeam").intValue());
        Document elo = payload.get("eloChange", Document.class);
        assertEquals(change.getWinnerOld(), elo.getInteger("winnerOld").intValue());
        assertEquals(change.getWinnerGain(), elo.getInteger("winnerGain").intValue());
        assertEquals(change.getWinnerNew(), elo.getInteger("winnerNew").intValue());
        assertEquals(change.getLoserOld(), elo.getInteger("loserOld").intValue());
        assertEquals(change.getLoserGain(), elo.getInteger("loserGain").intValue());
        assertEquals(change.getLoserNew(), elo.getInteger("loserNew").intValue());
        assertTrue(elo.getInteger("loserGain") < 0);
    }

    @Test public void unrankedRecordHasMapButNoFabricatedEloChange() throws Exception {
        Match match = match(kit(), MatchContext.GENERIC, false, 0,
                Collections.singletonList(UUID.randomUUID()), Collections.singletonList(UUID.randomUUID()));
        Arena arena = new Arena(); set(arena, "schematic", "map-a"); set(match, "arena", arena);
        MatchHistoryRecord record = new MatchHistoryRecord(match);
        assertEquals("map-a", record.getMapName());
        assertNull(record.getEloChange());
    }

    @Test public void oldPayloadWithoutMetadataStillLoadsAndKeepsRetentionAndResult() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        String payload = new Document("matchId", UUID.randomUUID().toString()).append("startedAt", 1000)
                .append("endedAt", 2000).append("kitId", "TEST").append("kitName", "Test kit")
                .append("ranked", true).append("winnerTeam", 0).append("endReason", "ENEMIES_ELIMINATED")
                .append("teams", Arrays.asList(Collections.singletonList(a.toString()), Collections.singletonList(b.toString())))
                .append("players", new Document()).toJson();
        MatchHistoryRecord record = MicetPvP.getGson().fromJson(payload, MatchHistoryRecord.class);
        assertNull(record.getMapName()); assertNull(record.getEloChange());
        assertEquals("胜利", record.result(a));
        assertEquals(2000L + MatchHistoryRecord.RETENTION_MILLIS, record.getExpiresAt());
        assertEquals(27, MatchHistoryRecord.LIMIT);
    }

    @Test public void historySnapshotListenerRunsAfterEloSettlement() throws Exception {
        EventHandler history = PostMatchInvGeneralListener.class.getMethod("onMatchEnd", MatchEndEvent.class)
                .getAnnotation(EventHandler.class);
        EventHandler elo = EloUpdateListener.class.getMethod("onMatchEnd", MatchEndEvent.class)
                .getAnnotation(EventHandler.class);
        assertTrue(history.priority().ordinal() > elo.priority().ordinal());
    }
}
