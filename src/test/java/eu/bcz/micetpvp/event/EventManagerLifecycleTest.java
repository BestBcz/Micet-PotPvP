package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.*;

public class EventManagerLifecycleTest {

    private PostMatchFixture f;
    private AtomicLong clock;
    private EventManager manager;
    private Arena sumoArenaA;
    private Arena sumoArenaB;

    @Before
    public void setup() throws Exception {
        f = new PostMatchFixture();
        clock = new AtomicLong(1_000_000L);
        manager = new EventManager(f.plugin, EventConfig.loadBundledDefault(), clock::get, null);
        set(f.plugin, "eventManager", manager);

        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getSpawnLocation()).thenReturn(new Location(world, 0, 65, 0));
        when(world.getChunkAt(anyInt(), anyInt())).thenReturn(mock(org.bukkit.Chunk.class));
        set(org.bukkit.Bukkit.getServer(), "worlds", Collections.singletonMap("world", world));
        sumoArenaA = buildArena("sumo-a", 1, world);
        sumoArenaB = buildArena("sumo-b", 2, world);

        manager.setArenaProvider(new EventManager.ArenaProvider() {
            @Override
            public Optional<Arena> allocate(EventType type) {
                if (type != EventType.SUMO) {
                    return Optional.empty();
                }
                if (!sumoArenaA.isInUse()) {
                    setInUse(sumoArenaA, true);
                    return Optional.of(sumoArenaA);
                }
                if (!sumoArenaB.isInUse()) {
                    setInUse(sumoArenaB, true);
                    return Optional.of(sumoArenaB);
                }
                return Optional.empty();
            }

            @Override
            public void release(Arena arena) {
                setInUse(arena, false);
            }
        });
    }

    @After
    public void cleanup() throws Exception {
        if (manager != null) manager.shutdown();
        if (f != null) f.close();
    }

    @Test
    public void publicHostEnforcesPermissionsCooldownAndAdminBypass() throws Exception {
        Player normal = f.player("Normal", 0);
        Player vip = f.player("Vip", 0);
        Player admin = f.player("Admin", 0);
        when(vip.hasPermission("micetpvp.event.host.sumo")).thenReturn(true);
        when(admin.hasPermission(EventType.ADMIN_PERMISSION)).thenReturn(true);

        EventOptions sumoOpts = EventOptions.builder().teamSize(1).build();
        assertNull(manager.hostPublic(normal, EventType.SUMO, sumoOpts));

        EventSession first = manager.hostPublic(vip, EventType.SUMO, sumoOpts);
        assertNotNull(first);
        assertEquals(EventState.RECRUITING, first.getState());
        assertTrue(sumoArenaA.isInUse());

        // VIP is on cooldown immediately after hosting.
        assertTrue(manager.getRemainingCooldownMillis(vip) > 0L);
        assertNull(manager.hostPublic(vip, EventType.SUMO, sumoOpts));

        // Advance clock past cooldown -> VIP can queue again.
        clock.addAndGet(301_000L);
        assertEquals(0L, manager.getRemainingCooldownMillis(vip));

        // Admin is exempt from cooldown and can run Tournament concurrently with a public Event!
        EventOptions tOpts = EventOptions.builder().kit(f.kit).teamSize(1).requiredTeams(4).build();
        EventSession tournament = manager.hostPublic(admin, EventType.TOURNAMENT, tOpts);
        assertNotNull(tournament);
        assertEquals(0L, manager.getRemainingCooldownMillis(admin));
        assertSame(tournament, manager.getActivePublicTournament());
        assertEquals(2, manager.getActivePublicSessions().size());
    }

    @Test
    public void partyEventIsFreeConcurrentWithPublicEventAndShutdownReleasesArenas() throws Exception {
        Player vip = f.player("Vip", 0);
        Player leader = f.player("Leader", 0);
        Player teammate = f.player("Teammate", 0);
        when(vip.hasPermission("micetpvp.event.host.sumo")).thenReturn(true);

        // Start a public Sumo event (occupies sumoArenaA)
        EventSession publicSumo = manager.hostPublic(vip, EventType.SUMO, EventOptions.builder().teamSize(1).build());
        assertNotNull(publicSumo);
        assertEquals(EventState.RECRUITING, publicSumo.getState());

        // Party leader without ANY host permission launches a concurrent party Sumo event (occupies sumoArenaB)
        Party party = allocate(Party.class);
        UUID partyId = UUID.randomUUID();
        set(party, "partyId", partyId);
        set(party, "leader", leader.getUniqueId());
        set(party, "members", new LinkedHashSet<>(Arrays.asList(leader.getUniqueId(), teammate.getUniqueId())));

        PartyHandler partyHandler = f.plugin.getPartyHandler();
        @SuppressWarnings("unchecked")
        Map<UUID, Party> cache = (Map<UUID, Party>) PostMatchFixture.field(PartyHandler.class, "playerPartyCache").get(partyHandler);
        cache.put(leader.getUniqueId(), party);
        cache.put(teammate.getUniqueId(), party);

        EventSession partySumo = manager.hostParty(leader, EventType.SUMO, EventOptions.builder().teamSize(1).build());
        assertNotNull(partySumo);
        assertEquals(EventScope.PARTY, partySumo.getScope());
        assertEquals(EventState.RUNNING, partySumo.getState());
        assertTrue(sumoArenaB.isInUse());
        assertTrue(partySumo.isParticipant(leader.getUniqueId()));
        assertTrue(partySumo.isParticipant(teammate.getUniqueId()));
        // Party event is NOT visible in public active list.
        assertFalse(manager.getActivePublicSessions().contains(partySumo));

        // Shutdown cleans up all sessions and releases every allocated arena.
        manager.shutdown();
        assertFalse(sumoArenaA.isInUse());
        assertFalse(sumoArenaB.isInUse());
        assertNull(manager.getSession(leader));
        assertNull(manager.getSession(teammate));
    }

    @Test
    public void missingArenaFailsGracefullyWithoutUninitializedCrash() throws Exception {
        Player admin = f.player("Admin", 0);
        when(admin.hasPermission(EventType.ADMIN_PERMISSION)).thenReturn(true);
        setInUse(sumoArenaA, true);
        setInUse(sumoArenaB, true);

        EventSession session = manager.hostPublic(admin, EventType.SUMO, EventOptions.builder().teamSize(1).build());
        assertNotNull(session);
        assertEquals(EventState.ENDED, session.getState());
        assertTrue(manager.getActivePublicSessions().isEmpty());
        assertTrue(manager.getQueuedPublicSessions().isEmpty());
    }

    private Arena buildArena(String name, int copy, World world) throws Exception {
        Arena arena = allocate(Arena.class);
        set(arena, "schematic", name);
        set(arena, "copy", copy);
        set(arena, "team1Spawn", new Location(world, 0, 65, 0));
        set(arena, "team2Spawn", new Location(world, 10, 65, 0));
        set(arena, "spectatorSpawn", new Location(world, 5, 70, 0));
        set(arena, "bounds", new eu.revils.revilspvp.kt.util.Cuboid(
                new Location(world, 0, 60, 0), new Location(world, 15, 80, 15)));
        set(arena, "chunkSnapshots", new HashMap<>());
        return arena;
    }

    private static void setInUse(Arena arena, boolean inUse) {
        try {
            set(arena, "inUse", inUse);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }
}
