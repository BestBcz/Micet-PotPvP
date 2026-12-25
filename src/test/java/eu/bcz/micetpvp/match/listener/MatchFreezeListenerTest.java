package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.freeze.PlayerFreezeHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.when;

public class MatchFreezeListenerTest {

    private PostMatchFixture f;
    private PlayerFreezeHandler freezeHandler;
    private MatchFreezeListener listener;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
        freezeHandler = new PlayerFreezeHandler(f.plugin);
        listener = new MatchFreezeListener(freezeHandler);
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) {
            f.close();
        }
    }

    @Test
    public void topFightSumoCaveUhcBedFightAndNewModesFreezeDuringCountdownAndUnfreezeOnStart() throws Exception {
        for (String kitId : new String[] {
                "TopFight", "TOP_FIGHT", "SUMO", "CAVEUHC", "BedFight",
                "PLACEMENT", "BlockFight", "SkyWars", "EmeraldRush", "FireballFight", "FBF"
        }) {
            Player alice = f.player("Alice-" + kitId, 0);
            Player bob = f.player("Bob-" + kitId, 0);
            when(alice.getWalkSpeed()).thenReturn(0.2F);
            when(bob.getWalkSpeed()).thenReturn(0.2F);
            when(alice.getFoodLevel()).thenReturn(20);
            when(bob.getFoodLevel()).thenReturn(20);
            when(alice.getActivePotionEffects()).thenReturn(Collections.emptyList());
            when(bob.getActivePotionEffects()).thenReturn(Collections.emptyList());

            Match match = buildMatch(kitId, alice, bob);
            assertTrue("Expected start freeze for " + kitId, MatchFreezeListener.usesStartFreeze(match));

            listener.onCountdownStart(new MatchCountdownStartEvent(match));
            assertTrue("Alice should be frozen during countdown for " + kitId, freezeHandler.isFrozen(alice));
            assertTrue("Bob should be frozen during countdown for " + kitId, freezeHandler.isFrozen(bob));

            listener.onMatchStart(new MatchStartEvent(match));
            assertFalse("Alice should unfreeze on match start for " + kitId, freezeHandler.isFrozen(alice));
            assertFalse("Bob should unfreeze on match start for " + kitId, freezeHandler.isFrozen(bob));
        }
    }

    @Test
    public void topFightUnfreezesOnEarlyEndAndNonFreezeKitNeverFreezes() throws Exception {
        Player alice = f.player("Alice", 0);
        Player bob = f.player("Bob", 0);
        when(alice.getWalkSpeed()).thenReturn(0.2F);
        when(bob.getWalkSpeed()).thenReturn(0.2F);
        when(alice.getFoodLevel()).thenReturn(20);
        when(bob.getFoodLevel()).thenReturn(20);
        when(alice.getActivePotionEffects()).thenReturn(Collections.emptyList());
        when(bob.getActivePotionEffects()).thenReturn(Collections.emptyList());

        Match topFight = buildMatch("TopFight", alice, bob);
        listener.onCountdownStart(new MatchCountdownStartEvent(topFight));
        assertTrue(freezeHandler.isFrozen(alice));

        listener.onMatchEnd(new MatchEndEvent(topFight));
        assertFalse(freezeHandler.isFrozen(alice));
        assertFalse(freezeHandler.isFrozen(bob));

        Match nodebuff = buildMatch("NODEBUFF", alice, bob);
        assertFalse(MatchFreezeListener.usesStartFreeze(nodebuff));
        listener.onCountdownStart(new MatchCountdownStartEvent(nodebuff));
        assertFalse(freezeHandler.isFrozen(alice));
        assertFalse(freezeHandler.isFrozen(bob));
    }

    private Match buildMatch(String kitId, Player a, Player b) throws Exception {
        KitType kit = kit();
        set(kit, "id", kitId);
        Match m = match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a.getUniqueId()),
                Collections.singletonList(b.getUniqueId()));
        set(m, "spectators", new HashSet<UUID>());
        return m;
    }
}
