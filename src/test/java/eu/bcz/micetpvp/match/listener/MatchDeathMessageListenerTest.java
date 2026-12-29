package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.bedfight.BedFightMatchData;
import eu.bcz.micetpvp.emeraldrush.EmeraldRushMatchData;
import eu.bcz.micetpvp.fireballfight.FireballFightMatchData;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.Before;
import org.junit.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static eu.bcz.micetpvp.match.listener.MatchDeathMessageListener.orbOpponents;
import static eu.bcz.micetpvp.match.listener.MatchDeathMessageListener.shouldPlayOrb;
import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class MatchDeathMessageListenerTest {
    private final UUID victim = UUID.randomUUID();
    private final UUID killer = UUID.randomUUID();
    private final UUID teammate = UUID.randomUUID();
    private final Player player = mock(Player.class);
    private final EntityDamageByEntityEvent hit = mock(EntityDamageByEntityEvent.class);
    private Match match;

    @Before public void setUp() throws Exception {
        match = MatchFixtures.match(null, MatchContext.GENERIC, false, -1,
                List.of(victim, teammate), List.of(killer));
        when(hit.getDamager()).thenReturn(player);
    }

    @Test public void ordinaryPlayerKillsAndPlayerProjectilesAreSilent() {
        assertFalse(shouldPlayOrb(match, false, hit, player));
        assertFalse(shouldPlayOrb(match, false, hit, null));
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(player);
        when(hit.getDamager()).thenReturn(arrow);
        assertFalse(shouldPlayOrb(match, false, hit, player));
        TNTPrimed tnt = mock(TNTPrimed.class);
        when(tnt.getSource()).thenReturn(player);
        when(hit.getDamager()).thenReturn(tnt);
        assertFalse(shouldPlayOrb(match, true, hit, player));
    }

    @Test public void onlyVictimRespawnMattersEvenOnTheLastAvailableLife() throws Exception {
        // None of these modes has a bed or life count available for the attacker.
        set(match, "bedFightData", allocate(BedFightMatchData.class));
        assertTrue(shouldPlayOrb(match, false, hit, player));
        assertFalse(shouldPlayOrb(match, true, hit, player));
        set(match, "bedFightData", null);
        set(match, "fireballFightData", allocate(FireballFightMatchData.class));
        assertTrue(shouldPlayOrb(match, false, hit, player));
        assertFalse(shouldPlayOrb(match, true, hit, player));
        set(match, "fireballFightData", null);
        set(match, "emeraldRushData", allocate(EmeraldRushMatchData.class));
        assertTrue(shouldPlayOrb(match, false, hit, player));
        assertFalse(shouldPlayOrb(match, true, hit, player));
    }

    @Test public void environmentAndMobsCanStillCreditAnEarlierHit() {
        var fall = mock(EntityDamageEvent.class);
        when(fall.getCause()).thenReturn(EntityDamageEvent.DamageCause.FALL);
        assertTrue(shouldPlayOrb(match, true, fall, player));
        assertTrue(shouldPlayOrb(match, false, fall, null));
        Zombie mob = mock(Zombie.class);
        when(hit.getDamager()).thenReturn(mob);
        assertTrue(shouldPlayOrb(match, true, hit, player));
        assertTrue(shouldPlayOrb(match, false, null, null));
        assertFalse(shouldPlayOrb(match, true, null, player));
    }

    @Test public void uncreditedVoidFallIncludesOpponentButOtherUncreditedDeathsDoNot() {
        var team = match.getTeam(victim);
        assertEquals(Set.of(killer), orbOpponents(match, team, null, true));
        assertEquals(Set.of(killer), orbOpponents(match, team, killer, true));
        assertEquals(Set.of(killer), orbOpponents(match, team, killer, false));
        assertTrue(orbOpponents(match, team, null, false).isEmpty());
        assertTrue(orbOpponents(match, team, teammate, false).isEmpty());
        assertTrue(orbOpponents(match, team, victim, false).isEmpty());
        assertTrue(orbOpponents(match, team, UUID.randomUUID(), false).isEmpty());
    }

    @Test public void teamFallsPreferActualKillerAndDoNotGuessInFfa() throws Exception {
        UUID other = UUID.randomUUID();
        Match teams = MatchFixtures.match(null, MatchContext.GENERIC, false, -1,
                List.of(victim, teammate), List.of(killer, other));
        assertEquals(Set.of(killer), orbOpponents(teams, teams.getTeam(victim), killer, true));
        assertEquals(Set.of(killer, other), orbOpponents(teams, teams.getTeam(victim), null, true));
        Match ffa = MatchFixtures.match(null, MatchContext.GENERIC, false, -1,
                List.of(victim), List.of(killer), List.of(other));
        assertTrue(orbOpponents(ffa, ffa.getTeam(victim), null, true).isEmpty());
        assertEquals(Set.of(killer), orbOpponents(ffa, ffa.getTeam(victim), killer, true));
    }

    @Test public void scoreAndVoidMarkersOnlyCoverTheSynchronousDeath() {
        when(player.getUniqueId()).thenReturn(victim);
        doAnswer(call -> {
            assertTrue(match.isScoreElimination(player));
            assertFalse(match.isHandlingVoidFall(player));
            return null;
        }).doAnswer(call -> {
            assertTrue(match.isHandlingVoidFall(player));
            assertFalse(match.isScoreElimination(player));
            return null;
        }).when(player).setHealth(0.0D);
        match.eliminateOnScore(player);
        assertFalse(match.isScoreElimination(player));
        match.handleVoidFall(player);
        assertFalse(match.isHandlingVoidFall(player));
    }
}
