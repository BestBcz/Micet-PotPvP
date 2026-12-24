package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.event.EventConfig.LootTier;
import eu.bcz.micetpvp.event.EventConfig.SkywarsTypeConfig;
import eu.bcz.micetpvp.event.mode.BracketsMode;
import eu.bcz.micetpvp.event.mode.LmsMode;
import eu.bcz.micetpvp.event.mode.SkywarsLootGenerator;
import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.match.listener.MatchSoupListener;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.bcz.micetpvp.util.VisibilityUtils;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class EventModesRuleTest {

    private PostMatchFixture f;
    private World world;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
        world = mock(World.class);
        when(world.getSpawnLocation()).thenReturn(new Location(world, 0, 65, 0));
        set(org.bukkit.Bukkit.getServer(), "worlds", Collections.singletonMap("world", world));
    }

    @After
    public void cleanup() throws Exception {
        if (f != null) f.close();
    }

    @Test
    public void bracketsModeNeverTriggersSumoFallElimination() throws Exception {
        Player p1 = f.player("FighterA", 0);
        Player p2 = f.player("FighterB", 0);

        BracketsMode brackets = new BracketsMode();
        Arena arena = allocate(Arena.class);
        set(arena, "team1Spawn", new Location(world, 0, 70, 0));
        set(arena, "team2Spawn", new Location(world, 10, 70, 0));
        set(arena, "spectatorSpawn", new Location(world, 5, 75, 0));
        set(arena, "chunkSnapshots", new HashMap<>());

        EventSession session = new EventSession(1, f.events, EventType.BRACKETS, EventScope.PUBLIC,
                p1.getUniqueId(), "FighterA", null, EventOptions.builder().kit(f.kit).build(), brackets);
        session.setArena(arena);
        session.setState(EventState.RUNNING);
        session.registerParticipantInternal(p1.getUniqueId());
        session.registerParticipantInternal(p2.getUniqueId());

        EventTeam t1 = new EventTeam(p1.getUniqueId());
        EventTeam t2 = new EventTeam(p2.getUniqueId());
        t1.setFighting(true);
        t2.setFighting(true);
        brackets.addTeam(t1);
        brackets.addTeam(t2);

        EventModeDispatcherListener dispatcher = new EventModeDispatcherListener(f.events);
        dispatcher.onMove(new PlayerMoveEvent(p1, new Location(world, 0, 70, 0), new Location(world, 0, 50, 0)));

        assertFalse("Falling below spawn in Brackets must NOT eliminate player", t1.isEliminated(p1.getUniqueId()));
        assertEquals(EventState.RUNNING, session.getState());
    }

    @Test
    public void eventArenaPlayersAreExcludedFromLobbyBlockedInValidationAndIsolatedInVisibility() throws Exception {
        Player fighter = f.player("Fighter", 0);
        Player spectator = f.player("Spec", 0);
        Player lobbyPlayer = f.player("LobbyGuy", 0);

        EventSession session = new EventSession(1, f.events, EventType.SUMO, EventScope.PUBLIC,
                fighter.getUniqueId(), "Fighter", null, EventOptions.builder().build(), new SumoMode());
        session.setState(EventState.RUNNING);
        session.registerParticipantInternal(fighter.getUniqueId());
        session.addSpectator(spectator, false);

        // LobbyHandler.isInLobby returns false for players inside an Event arena!
        assertFalse(f.plugin.getLobbyHandler().isInLobby(fighter));
        assertFalse(f.plugin.getLobbyHandler().isInLobby(spectator));
        assertTrue(f.plugin.getLobbyHandler().isInLobby(lobbyPlayer));

        // Validation blocks queueing/dueling while inside Event!
        assertFalse(MicetPvPValidation.canJoinQueue(fighter));
        assertFalse(MicetPvPValidation.canSendDuel(fighter, lobbyPlayer));

        // Visibility isolates Event arena from lobby & hides Event spectators from fighters!
        assertFalse(VisibilityUtils.shouldSeePlayer(lobbyPlayer, fighter));
        assertFalse(VisibilityUtils.shouldSeePlayer(fighter, lobbyPlayer));
        assertFalse(VisibilityUtils.shouldSeePlayer(fighter, spectator));
        assertTrue(VisibilityUtils.shouldSeePlayer(spectator, fighter));
    }

    @Test
    public void lmsTracksKillsInMemoryWithoutMutatingVanillaStatisticAndEndsOnLeave() throws Exception {
        Player p1 = f.player("Alpha", 0);
        Player p2 = f.player("Beta", 0);
        LmsMode lms = new LmsMode();
        Arena arena = allocate(Arena.class);
        set(arena, "eventSpawns", Arrays.asList(new Location(world, 0, 65, 0), new Location(world, 20, 65, 0)));
        set(arena, "team1Spawn", new Location(world, 0, 65, 0));
        set(arena, "chunkSnapshots", new HashMap<>());

        EventSession session = new EventSession(1, f.events, EventType.LMS, EventScope.PUBLIC,
                p1.getUniqueId(), "Alpha", null, EventOptions.builder().kit(f.kit).build(), lms);
        session.setArena(arena);
        session.registerParticipantInternal(p1.getUniqueId());
        session.registerParticipantInternal(p2.getUniqueId());
        session.setState(EventState.RUNNING);
        lms.onStart(session);

        // Vanilla PLAYER_KILLS statistic is never wiped!
        verify(p1, never()).setStatistic(eq(Statistic.PLAYER_KILLS), anyInt());
        verify(p2, never()).setStatistic(eq(Statistic.PLAYER_KILLS), anyInt());

        // Leaving LMS triggers elimination and ends the event cleanly (fixing stuck-game bug).
        session.removePlayer(p2.getUniqueId(), false, false);
        assertEquals(EventState.ENDED, session.getState());
    }

    @Test
    public void soupListenerOnlyHealsInSoupEventWhenBelowMaxHealth() throws Exception {
        Player p1 = f.player("SoupUser", 0);
        when(p1.getHealth()).thenReturn(14.0D);
        when(p1.getMaxHealth()).thenReturn(20.0D);
        ItemStack soup = new ItemStack(Material.MUSHROOM_SOUP);
        when(p1.getItemInHand()).thenReturn(soup);

        // Sumo event does NOT allow soup healing!
        EventSession sumoSession = new EventSession(1, f.events, EventType.SUMO, EventScope.PUBLIC,
                p1.getUniqueId(), "SoupUser", null, EventOptions.builder().build(), new SumoMode());
        sumoSession.setState(EventState.RUNNING);
        sumoSession.registerParticipantInternal(p1.getUniqueId());

        MatchSoupListener listener = new MatchSoupListener();
        listener.onPlayerInteract(new PlayerInteractEvent(p1, Action.RIGHT_CLICK_AIR, soup, null, BlockFace.SELF));
        assertEquals(Material.MUSHROOM_SOUP, soup.getType());

        // Brackets with SOUP kit heals when fighting and below max HP.
        set(f.kit, "healingMethod", HealingMethod.SOUP);
        BracketsMode brackets = new BracketsMode();
        EventSession bracketsSession = new EventSession(2, f.events, EventType.BRACKETS, EventScope.PUBLIC,
                p1.getUniqueId(), "SoupUser", null, EventOptions.builder().kit(f.kit).build(), brackets);
        bracketsSession.setState(EventState.RUNNING);
        bracketsSession.registerParticipantInternal(p1.getUniqueId());
        EventTeam team = new EventTeam(p1.getUniqueId());
        team.setFighting(true);
        brackets.addTeam(team);

        listener.onPlayerInteract(new PlayerInteractEvent(p1, Action.RIGHT_CLICK_AIR, soup, null, BlockFace.SELF));
        assertEquals(Material.BOWL, soup.getType());
        verify(p1).setHealth(20.0D);
    }

    @Test
    public void skywarsLootResolvesTiersAndGeneratesItemsFromYaml() {
        EventConfig config = EventConfig.loadBundledDefault();
        SkywarsTypeConfig classic = config.getSkywarsType("Classic");
        SkywarsTypeConfig micet = config.getSkywarsType("MicetPvP");
        assertNotNull(classic);
        assertNotNull(micet);

        List<Location> spawns = Collections.singletonList(new Location(world, 0, 65, 0));
        assertEquals(LootTier.NORMAL, SkywarsLootGenerator.resolveTier(new Location(world, 5, 65, 0), spawns, 15.0D, 30.0D));
        assertEquals(LootTier.BUFFED, SkywarsLootGenerator.resolveTier(new Location(world, 20, 65, 0), spawns, 15.0D, 30.0D));
        assertEquals(LootTier.GODLY, SkywarsLootGenerator.resolveTier(new Location(world, 35, 65, 0), spawns, 15.0D, 30.0D));

        List<ItemStack> items = SkywarsLootGenerator.generate(null, micet, LootTier.BUFFED, new Random(123L));
        assertFalse(items.isEmpty());
    }
}
