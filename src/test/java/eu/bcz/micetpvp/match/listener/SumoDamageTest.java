package eu.bcz.micetpvp.match.listener;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import com.qrakn.morpheus.game.GameState;
import com.qrakn.morpheus.game.event.impl.brackets.BracketsGameEventListeners;
import com.qrakn.morpheus.game.event.impl.sumo.SumoGameEvent;
import com.qrakn.morpheus.game.event.impl.sumo.SumoGameEventListeners;
import com.qrakn.morpheus.game.event.impl.sumo.SumoGameEventLogic;
import com.qrakn.morpheus.game.util.team.GameTeam;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class SumoDamageTest {

    private Object previousPlugin;
    private Player alice;
    private Player bob;
    private Player teammate;
    private Player outsider;
    private KitType sumoKit;
    private Match sumoMatch;
    private Map<UUID, Match> playingCache;
    private MatchGeneralListener generalListener;
    private MatchSoupListener soupListener;

    @Before
    public void setup() throws Exception {
        Field instance = MicetPvP.class.getDeclaredField("instance");
        instance.setAccessible(true);
        previousPlugin = instance.get(null);

        alice = mockPlayer();
        bob = mockPlayer();
        teammate = mockPlayer();
        outsider = mockPlayer();

        sumoKit = MatchFixtures.kit();
        set(sumoKit, "id", "SUMO");
        set(sumoKit, "healingMethod", HealingMethod.POTIONS);
        set(sumoKit, "noHunger", false);

        sumoMatch = MatchFixtures.match(sumoKit, MatchContext.GENERIC, false, -1,
                Arrays.asList(alice.getUniqueId(), teammate.getUniqueId()),
                Collections.singletonList(bob.getUniqueId()));
        set(sumoMatch, "state", MatchState.IN_PROGRESS);
        set(sumoMatch, "spectators", new HashSet<UUID>());
        set(sumoMatch, "lastDamagers", new HashMap<UUID, UUID>());

        MatchHandler matchHandler = allocate(MatchHandler.class);
        playingCache = new HashMap<>();
        playingCache.put(alice.getUniqueId(), sumoMatch);
        playingCache.put(teammate.getUniqueId(), sumoMatch);
        playingCache.put(bob.getUniqueId(), sumoMatch);
        set(matchHandler, "playingMatchCache", playingCache);
        set(matchHandler, "spectatingMatchCache", new HashMap<UUID, Match>());

        MicetPvP plugin = allocate(MicetPvP.class);
        set(plugin, "matchHandler", matchHandler);
        instance.set(null, plugin);

        generalListener = new MatchGeneralListener();
        soupListener = new MatchSoupListener();
    }

    @After
    public void cleanup() throws Exception {
        Field instance = MicetPvP.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, previousPlugin);
        runningGames().clear();
    }

    @SuppressWarnings("unchecked")
    private List<Game> runningGames() throws Exception {
        Field field = GameQueue.class.getDeclaredField("runningGames");
        field.setAccessible(true);
        return (List<Game>) field.get(GameQueue.INSTANCE);
    }

    private Player mockPlayer() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getType()).thenReturn(EntityType.PLAYER);
        return player;
    }

    @Test
    public void opposingPlayerMeleeAttackIsAllowedWithZeroDamage() {
        EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(
                bob, alice, DamageCause.ENTITY_ATTACK, 4.0D);

        generalListener.onEntityDamageByEntity(event);
        generalListener.onSumoDamage(event);

        assertFalse("Opposing player attacks must be allowed in Sumo", event.isCancelled());
        assertEquals(0.0D, event.getDamage(), 1e-6);
        assertEquals(bob.getUniqueId(), sumoMatch.getLastDamagers().get(alice.getUniqueId()));
    }

    @Test
    public void opposingPlayerProjectileAttackIsAllowedWithZeroDamage() {
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(bob);
        EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(
                arrow, alice, DamageCause.PROJECTILE, 3.0D);

        generalListener.onEntityDamageByEntity(event);
        generalListener.onSumoDamage(event);

        assertFalse("Opposing player projectile hits must be allowed in Sumo", event.isCancelled());
        assertEquals(0.0D, event.getDamage(), 1e-6);
    }

    @Test
    public void teammateAndOutsiderAttacksAreCancelledInSumo() {
        EntityDamageByEntityEvent friendlyFire = new EntityDamageByEntityEvent(
                teammate, alice, DamageCause.ENTITY_ATTACK, 2.0D);
        generalListener.onSumoDamage(friendlyFire);
        assertTrue("Teammate damage must be cancelled in Sumo", friendlyFire.isCancelled());

        EntityDamageByEntityEvent outsiderHit = new EntityDamageByEntityEvent(
                outsider, alice, DamageCause.ENTITY_ATTACK, 2.0D);
        generalListener.onSumoDamage(outsiderHit);
        assertTrue("Outsider damage must be cancelled in Sumo", outsiderHit.isCancelled());
    }

    @Test
    public void nonPlayerEntityDamageIsCancelledInSumo() {
        Zombie zombie = mock(Zombie.class);
        EntityDamageByEntityEvent mobHit = new EntityDamageByEntityEvent(
                zombie, alice, DamageCause.ENTITY_ATTACK, 3.0D);

        generalListener.onEntityDamageByEntity(mobHit);
        generalListener.onSumoDamage(mobHit);

        assertTrue("Non-player entity damage must be cancelled in Sumo", mobHit.isCancelled());
    }

    @Test
    public void environmentalDamageCausesAreCancelledInSumo() {
        List<DamageCause> environmentalCauses = Arrays.asList(
                DamageCause.FALL,
                DamageCause.FIRE,
                DamageCause.FIRE_TICK,
                DamageCause.LAVA,
                DamageCause.CONTACT,
                DamageCause.DROWNING,
                DamageCause.SUFFOCATION,
                DamageCause.VOID,
                DamageCause.LIGHTNING,
                DamageCause.STARVATION,
                DamageCause.POISON,
                DamageCause.WITHER,
                DamageCause.MAGIC,
                DamageCause.BLOCK_EXPLOSION,
                DamageCause.FALLING_BLOCK,
                DamageCause.CUSTOM
        );

        for (DamageCause cause : environmentalCauses) {
            EntityDamageEvent event = new EntityDamageEvent(alice, cause, 3.0D);
            generalListener.onSumoDamage(event);
            assertTrue("Environmental cause " + cause + " must be cancelled in Sumo", event.isCancelled());
        }

        verify(alice, times(1)).setFallDistance(0.0F);
        verify(alice, times(3)).setFireTicks(0);
    }

    @Test
    public void enderPearlFallDamageIsCancelledInSumo() {
        EnderPearl pearl = mock(EnderPearl.class);
        when(pearl.getShooter()).thenReturn(bob);
        EntityDamageByEntityEvent pearlFall = new EntityDamageByEntityEvent(
                pearl, alice, DamageCause.FALL, 5.0D);

        generalListener.onEntityDamageByEntity(pearlFall);
        generalListener.onSumoDamage(pearlFall);

        assertTrue("Fall damage from enderpearl must be cancelled in Sumo", pearlFall.isCancelled());
        verify(alice).setFallDistance(0.0F);
    }

    @Test
    public void nonSumoMatchesAreNotAffectedBySumoDamageHandler() throws Exception {
        KitType nodebuff = MatchFixtures.kit();
        set(nodebuff, "id", "NODEBUFF");
        Match normalMatch = MatchFixtures.match(nodebuff, MatchContext.GENERIC, false, -1,
                Collections.singletonList(alice.getUniqueId()),
                Collections.singletonList(bob.getUniqueId()));
        set(normalMatch, "state", MatchState.IN_PROGRESS);
        playingCache.put(alice.getUniqueId(), normalMatch);
        playingCache.put(bob.getUniqueId(), normalMatch);

        EntityDamageEvent fallEvent = new EntityDamageEvent(alice, DamageCause.FALL, 4.0D);
        generalListener.onSumoDamage(fallEvent);
        assertFalse("Non-Sumo fall damage must not be cancelled by Sumo handler", fallEvent.isCancelled());

        EntityDamageEvent fireEvent = new EntityDamageEvent(alice, DamageCause.FIRE, 2.0D);
        generalListener.onSumoDamage(fireEvent);
        assertFalse("Non-Sumo fire damage must not be cancelled by Sumo handler", fireEvent.isCancelled());
    }

    @Test
    public void sumoPreventsHungerLossDuringInProgressWithoutTouchingCountdownFreeze() throws Exception {
        FoodLevelChangeEvent inProgressFood = new FoodLevelChangeEvent(alice, 19);
        soupListener.onFoodLevelChange(inProgressFood);
        assertEquals(20, inProgressFood.getFoodLevel());

        set(sumoMatch, "state", MatchState.COUNTDOWN);
        FoodLevelChangeEvent countdownFood = new FoodLevelChangeEvent(alice, 0);
        soupListener.onFoodLevelChange(countdownFood);
        assertEquals(0, countdownFood.getFoodLevel());
    }

    @Test
    public void morpheusSumoEventOnlyAllowsOpposingPlayerAttacks() throws Exception {
        Game game = allocate(Game.class);
        SumoGameEventLogic logic = new SumoGameEventLogic(game);
        GameTeam teamA = new GameTeam(alice);
        GameTeam teamB = new GameTeam(bob);
        teamA.setFighting(true);
        teamB.setFighting(true);
        logic.getParticipants().add(teamA);
        logic.getParticipants().add(teamB);

        set(game, "event", SumoGameEvent.INSTANCE);
        set(game, "logic", logic);
        set(game, "state", GameState.RUNNING);
        set(game, "players", new HashSet<>(Arrays.asList(alice, bob)));
        set(game, "spectators", new HashSet<Player>());
        runningGames().add(game);

        SumoGameEventListeners sumoEventListeners = new SumoGameEventListeners();
        BracketsGameEventListeners bracketsListeners = new BracketsGameEventListeners();

        EntityDamageByEntityEvent pvp = new EntityDamageByEntityEvent(
                bob, alice, DamageCause.ENTITY_ATTACK, 3.0D);
        pvp.setCancelled(true);
        sumoEventListeners.onPlayerDamageEvent(pvp);
        bracketsListeners.onPlayerDamageEvent(pvp);
        bracketsListeners.onEntityDamageByEntityEvent(pvp);
        assertFalse("Opposing fighter attack must be allowed in Morpheus Sumo event", pvp.isCancelled());
        assertEquals(0.0D, pvp.getDamage(), 1e-6);

        EntityDamageEvent fall = new EntityDamageEvent(alice, DamageCause.FALL, 4.0D);
        sumoEventListeners.onPlayerDamageEvent(fall);
        bracketsListeners.onPlayerDamageEvent(fall);
        assertTrue("Fall damage must be cancelled in Morpheus Sumo event", fall.isCancelled());

        EntityDamageEvent fire = new EntityDamageEvent(alice, DamageCause.FIRE, 2.0D);
        sumoEventListeners.onPlayerDamageEvent(fire);
        bracketsListeners.onPlayerDamageEvent(fire);
        assertTrue("Fire damage must be cancelled in Morpheus Sumo event", fire.isCancelled());

        EntityDamageEvent cactus = new EntityDamageEvent(alice, DamageCause.CONTACT, 1.0D);
        sumoEventListeners.onPlayerDamageEvent(cactus);
        bracketsListeners.onPlayerDamageEvent(cactus);
        assertTrue("Cactus damage must be cancelled in Morpheus Sumo event", cactus.isCancelled());
    }
}
