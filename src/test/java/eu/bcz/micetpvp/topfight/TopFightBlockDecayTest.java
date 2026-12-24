package eu.bcz.micetpvp.topfight;

import org.bukkit.Material;
import org.bukkit.util.BlockVector;
import org.junit.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class TopFightBlockDecayTest {

    @Test
    public void topFightBlocksCrackDuringFinalThreeSecondsAndExpireAtEightSeconds() {
        assertEquals(-1, TopFightBlockDecayTracker.computeCrackStage(120, 60));
        assertEquals(-1, TopFightBlockDecayTracker.computeCrackStage(61, 60));
        assertEquals(0, TopFightBlockDecayTracker.computeCrackStage(60, 60));
        assertEquals(5, TopFightBlockDecayTracker.computeCrackStage(30, 60));
        assertEquals(9, TopFightBlockDecayTracker.computeCrackStage(1, 60));
        assertEquals(-1, TopFightBlockDecayTracker.computeCrackStage(0, 60));

        TopFightBlockDecayTracker tracker = new TopFightBlockDecayTracker(null);
        UUID placer = UUID.randomUUID();
        BlockVector b1 = new BlockVector(1, 64, 1);
        BlockVector b2 = new BlockVector(2, 64, 1);
        tracker.trackVector(b1, 160L, placer, Material.WOOL, (byte) 11);
        tracker.trackVector(b2, 160L, placer, Material.WOOL, (byte) 11);

        tracker.cancelVector(b2);
        assertEquals(1, tracker.getTrackedCount());

        Map<BlockVector, TopFightBlockDecayTracker.TrackedBlock> expiredBefore = tracker.advance(155L, 60L);
        assertTrue(expiredBefore.isEmpty());
        assertEquals(1, tracker.getTrackedCount());

        Map<BlockVector, TopFightBlockDecayTracker.TrackedBlock> expiredAt8s = tracker.advance(5L, 60L);
        assertEquals(1, expiredAt8s.size());
        assertTrue(expiredAt8s.containsKey(b1));
        assertEquals(placer, expiredAt8s.get(b1).placerUuid);
        assertEquals(Material.WOOL, expiredAt8s.get(b1).material);
        assertEquals(0, tracker.getTrackedCount());
    }
}
