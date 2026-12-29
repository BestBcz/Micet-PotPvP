package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.bedfight.BedFightMatchData;
import eu.bcz.micetpvp.blockfight.BlockFightMatchData;
import eu.bcz.micetpvp.emeraldrush.EmeraldRushMatchData;
import eu.bcz.micetpvp.fireballfight.FireballFightMatchData;
import eu.bcz.micetpvp.match.Match;
import org.junit.Test;

import java.util.UUID;

import static eu.bcz.micetpvp.match.listener.MatchDeathMessageListener.shouldPlayOrb;
import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MatchDeathMessageListenerTest {
    private final UUID victim = UUID.randomUUID();
    private final UUID killer = UUID.randomUUID();

    @Test public void ordinaryEliminationsOnlyNotifyTheVisibleKiller() throws Exception {
        Match match = allocate(Match.class);
        assertFalse(shouldPlayOrb(match, false, victim, null, victim));
        assertFalse(shouldPlayOrb(match, false, victim, victim, victim));
        assertFalse(shouldPlayOrb(match, false, victim, killer, victim));
        assertFalse(shouldPlayOrb(match, false, victim, killer, UUID.randomUUID()));
        assertTrue(shouldPlayOrb(match, false, victim, killer, killer));
    }

    @Test public void onlyNonFinalLivesNotifyTheVictimInRespawnModes() throws Exception {
        Match match = allocate(Match.class);
        checkLives(match, "bedFightData", allocate(BedFightMatchData.class));
        checkLives(match, "fireballFightData", allocate(FireballFightMatchData.class));
        checkLives(match, "emeraldRushData", allocate(EmeraldRushMatchData.class));
    }

    private void checkLives(Match match, String field, Object mode) throws Exception {
        set(match, field, mode);
        assertTrue(shouldPlayOrb(match, false, victim, null, victim));
        assertTrue(shouldPlayOrb(match, false, victim, killer, killer));
        assertFalse(shouldPlayOrb(match, true, victim, killer, victim));
        assertTrue(shouldPlayOrb(match, true, victim, killer, killer));
        set(match, field, null);
    }

    @Test public void blockFightScoreAndDeathNeverDoubleNotifyTheKiller() throws Exception {
        Match match = allocate(Match.class);
        BlockFightMatchData mode = allocate(BlockFightMatchData.class);
        set(match, "blockFightData", mode);
        assertTrue(shouldPlayOrb(match, false, victim, killer, killer));
        set(mode, "resolvingVoidWin", true);
        assertFalse(shouldPlayOrb(match, false, victim, killer, victim));
        assertFalse(shouldPlayOrb(match, false, victim, killer, killer));
    }
}
