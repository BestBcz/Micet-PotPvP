package eu.bcz.micetpvp.bedfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotNavigationTask;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.match.listener.MatchGeneralListener;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.*;

import java.lang.reflect.Field;
import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class BedFightProtectionTest {
    private Object previousPlugin;
    private Object previousServer;
    private int previousTick;
    private Field tick;
    private Player alice, bob;
    private Match match;
    private BedFightMatchData data;
    private final BedFightListener listener = new BedFightListener();

    @Before public void setup() throws Exception {
        Field server = Bukkit.class.getDeclaredField("server"); server.setAccessible(true);
        previousServer = server.get(null);
        server.set(null, allocate(CraftServer.class));
        tick = BotNavigationTask.class.getDeclaredField("serverTick"); tick.setAccessible(true);
        previousTick = tick.getInt(null); tick.setInt(null, 100);
        Field instance = MicetPvP.class.getDeclaredField("instance"); instance.setAccessible(true);
        previousPlugin = instance.get(null);
        alice = player(); bob = player();
        match = MatchFixtures.match(kit(), MatchContext.GENERIC, false, -1,
                Collections.singletonList(alice.getUniqueId()), Collections.singletonList(bob.getUniqueId()));
        set(match, "state", MatchState.IN_PROGRESS);
        set(match, "lastDamagers", new HashMap<UUID, UUID>());
        data = allocate(BedFightMatchData.class);
        set(data, "match", match);
        for (Field field : BedFightMatchData.class.getDeclaredFields()) {
            field.setAccessible(true);
            if (Map.class.isAssignableFrom(field.getType())) field.set(data, new HashMap<>());
            if (Set.class.isAssignableFrom(field.getType())) field.set(data, new HashSet<>());
        }
        set(match, "bedFightData", data);
        MatchHandler matches = allocate(MatchHandler.class);
        Map<UUID, Match> playing = new HashMap<>();
        playing.put(alice.getUniqueId(), match); playing.put(bob.getUniqueId(), match);
        set(matches, "playingMatchCache", playing);
        set(matches, "spectatingMatchCache", new HashMap<UUID, Match>());
        MicetPvP plugin = allocate(MicetPvP.class);
        set(plugin, "matchHandler", matches);
        instance.set(null, plugin);
    }

    @After public void cleanup() throws Exception {
        Field server = Bukkit.class.getDeclaredField("server"); server.setAccessible(true);
        server.set(null, previousServer);
        tick.setInt(null, previousTick);
        Field instance = MicetPvP.class.getDeclaredField("instance"); instance.setAccessible(true);
        instance.set(null, previousPlugin);
    }

    @Test public void protectionBlocksBothDirectionsForExactlyThirtyTicks() throws Exception {
        data.protectSpawn(alice);
        for (int now : new int[] {100, 110, 129}) {
            tick.setInt(null, now);
            assertBlocked(hit(alice, bob), true);
            assertBlocked(hit(bob, alice), true);
        }
        tick.setInt(null, 130);
        assertBlocked(hit(alice, bob), false);
        assertBlocked(hit(bob, alice), false);
        assertFalse(data.isSpawnProtected(alice));
    }

    @Test public void projectilesUseTheShootersProtectionInBothDirections() {
        Arrow aliceArrow = mock(Arrow.class), bobArrow = mock(Arrow.class);
        when(aliceArrow.getShooter()).thenReturn(alice);
        when(bobArrow.getShooter()).thenReturn(bob);
        data.protectSpawn(alice);
        assertBlocked(hit(aliceArrow, bob), true);
        assertBlocked(hit(bobArrow, alice), true);
    }

    @Test public void blockedHitsNeverReplaceLastDamagerAttribution() {
        UUID previous = UUID.randomUUID();
        match.getLastDamagers().put(bob.getUniqueId(), previous);
        data.protectSpawn(alice);
        EntityDamageByEntityEvent event = hit(alice, bob);
        listener.onCombatProtection(event);
        new MatchGeneralListener().onEntityDamageByEntity(event);
        assertTrue(event.isCancelled());
        assertEquals(previous, match.getLastDamagers().get(bob.getUniqueId()));
    }

    @Test public void repeatedProtectionAndQuitCannotLeaveAnOldDeadline() throws Exception {
        data.protectSpawn(alice);
        tick.setInt(null, 120);
        data.protectSpawn(alice);
        tick.setInt(null, 130);
        assertTrue(data.isSpawnProtected(alice));
        listener.onQuit(new PlayerQuitEvent(alice, ""));
        assertFalse(data.isSpawnProtected(alice));
        data.protectSpawn(alice);
        data.clear();
        assertFalse(data.isSpawnProtected(alice));
    }

    @Test public void environmentalDamageRemainsBlockedDuringProtection() {
        data.protectSpawn(alice);
        EntityDamageEvent event = new EntityDamageEvent(alice, EntityDamageEvent.DamageCause.FIRE, 1D);
        listener.onCombatProtection(event);
        assertTrue(event.isCancelled());
    }

    private void assertBlocked(EntityDamageByEntityEvent event, boolean expected) {
        listener.onCombatProtection(event);
        assertEquals(expected, event.isCancelled());
    }

    private Player player() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getType()).thenReturn(EntityType.PLAYER);
        return player;
    }

    private EntityDamageByEntityEvent hit(Entity attacker, Player victim) {
        return new EntityDamageByEntityEvent(attacker, victim,
                attacker instanceof Projectile ? EntityDamageEvent.DamageCause.PROJECTILE
                        : EntityDamageEvent.DamageCause.ENTITY_ATTACK, 1D);
    }
}
