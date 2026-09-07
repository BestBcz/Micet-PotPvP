package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.BukkitTestSupport;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.util.FancyPlayerInventory;
import org.bukkit.entity.Player;
import org.junit.*;
import java.util.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class SpectatorInventoryTest {
    private Player viewer;
    private Player target;
    private Match match;
    private Map<UUID, Match> playing;
    private Map<UUID, Match> spectating;
    private MatchTeam targetTeam;

    @BeforeClass public static void setupBukkit() { BukkitTestSupport.initialize(); }
    @Before public void setup() {
        viewer = player();
        target = player();
        match = BukkitTestSupport.allocate(Match.class);
        targetTeam = new MatchTeam(target.getUniqueId());
        BukkitTestSupport.field(match, Match.class, "teams", Arrays.asList(targetTeam, new MatchTeam(UUID.randomUUID())));
        BukkitTestSupport.field(match, Match.class, "spectators", new HashSet<>(Collections.singleton(viewer.getUniqueId())));
        state(MatchState.IN_PROGRESS);
        MatchHandler handler = BukkitTestSupport.allocate(MatchHandler.class);
        playing = new HashMap<>();
        playing.put(target.getUniqueId(), match);
        spectating = new HashMap<>();
        spectating.put(viewer.getUniqueId(), match);
        BukkitTestSupport.field(handler, MatchHandler.class, "playingMatchCache", playing);
        BukkitTestSupport.field(handler, MatchHandler.class, "spectatingMatchCache", spectating);
        MicetPvP plugin = BukkitTestSupport.allocate(MicetPvP.class);
        BukkitTestSupport.field(plugin, MicetPvP.class, "matchHandler", handler);
        BukkitTestSupport.field(null, MicetPvP.class, "instance", plugin);
    }
    @After public void cleanup() { BukkitTestSupport.field(null, MicetPvP.class, "instance", null); }

    private Player player() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        return player;
    }
    private void state(MatchState state) { BukkitTestSupport.field(match, Match.class, "state", state); }

    @Test public void spectatorCanInspectALivingPlayerWhileMatchContinues() {
        assertTrue(FancyPlayerInventory.canView(viewer, target, match));
    }
    @Test public void endingTerminatedAndCountdownMatchesRejectViewing() {
        for (MatchState state : Arrays.asList(MatchState.ENDING, MatchState.TERMINATED, MatchState.COUNTDOWN)) {
            state(state);
            assertFalse(FancyPlayerInventory.canView(viewer, target, match));
        }
    }
    @Test public void eliminatedTargetsAreNotEligibleEvenIfTheyWereInTheSameTeam() {
        targetTeam.markDead(target.getUniqueId());
        assertFalse(FancyPlayerInventory.canView(viewer, target, match));
    }
    @Test public void leavingRespawningOrSwitchingMatchesInvalidatesView() {
        spectating.remove(viewer.getUniqueId());
        assertFalse(FancyPlayerInventory.canView(viewer, target, match));
        spectating.put(viewer.getUniqueId(), match);
        playing.put(target.getUniqueId(), BukkitTestSupport.allocate(Match.class));
        assertFalse(FancyPlayerInventory.canView(viewer, target, match));
        playing.put(target.getUniqueId(), match);
        spectating.put(target.getUniqueId(), match);
        assertFalse(FancyPlayerInventory.canView(viewer, target, match));
    }
    @Test public void offlineTargetCannotBeReadFromAnOldSession() {
        when(target.isOnline()).thenReturn(false);
        assertFalse(FancyPlayerInventory.canView(viewer, target, match));
    }
}
