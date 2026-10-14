package eu.bcz.micetpvp.bedfight;

import eu.bcz.micetpvp.Micet.botduel.BotNavigationTask;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import java.lang.reflect.Field;
import java.util.*;
import org.bukkit.util.BlockVector;
import org.junit.Test;
import static org.junit.Assert.*;

public class BedFightStateTest {
    @Test public void bedCoordinateAccessCannotMutateTheMatch() throws Exception {
        BedFightMatchData data=MatchFixtures.allocate(BedFightMatchData.class);
        MatchTeam team=new MatchTeam(new UUID(1,2));
        Map<MatchTeam,Set<BlockVector>> beds=new IdentityHashMap<>();
        beds.put(team,new HashSet<>(Collections.singleton(new BlockVector(1,64,3))));
        MatchFixtures.set(data,"bedBlocks",beds);
        Set<BlockVector> copy=data.getBedBlocks(team);
        copy.iterator().next().setX(99);
        assertEquals(1,data.getBedBlocks(team).iterator().next().getBlockX());
        assertTrue(data.getBedBlocks(new MatchTeam(new UUID(3,4))).isEmpty());
        try { copy.clear(); fail("mutable bed collection"); } catch(UnsupportedOperationException expected) { }
    }
    @Test public void respawnCountdownUsesServerTicksAndClampsAtZero() throws Exception {
        Field clock=BotNavigationTask.class.getDeclaredField("serverTick"); clock.setAccessible(true);
        int previous=clock.getInt(null);
        try {
            UUID uuid=new UUID(5,6);
            BedFightMatchData data=MatchFixtures.allocate(BedFightMatchData.class);
            Set<UUID> respawning=new HashSet<>(Collections.singleton(uuid));
            Map<UUID,Integer> deadlines=new HashMap<>(); deadlines.put(uuid,70);
            MatchFixtures.set(data,"respawning",respawning); MatchFixtures.set(data,"respawnDeadlines",deadlines);
            clock.setInt(null,10); assertEquals(60,data.getRemainingRespawnTicks(uuid));
            clock.setInt(null,25); assertEquals(45,data.getRemainingRespawnTicks(uuid));
            clock.setInt(null,80); assertEquals(0,data.getRemainingRespawnTicks(uuid));
            respawning.clear(); assertEquals(0,data.getRemainingRespawnTicks(uuid));
        } finally { clock.setInt(null,previous); }
    }
}
