package eu.bcz.micetpvp.blockfight;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import net.minecraft.server.v1_8_R3.EntityPlayer;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class BlockFightRulesTest {

    @Test
    public void kitTypeMatchesPlacementAndBlockFightWithoutAffectingTopFight() throws Exception {
        for (String id : Arrays.asList("PLACEMENT", "Placement", "BlockPlacement", "Block_Placement", "BlockFight", "block-fight")) {
            KitType kit = allocate(KitType.class);
            set(kit, "id", id);
            assertTrue(id, kit.isBlockFight());
            assertFalse(id, kit.isTopFight());
        }

        KitType topFight = allocate(KitType.class);
        set(topFight, "id", "TopFight");
        assertTrue(topFight.isTopFight());
        assertFalse(topFight.isBlockFight());
    }

    @Test
    public void hitTrackingReachesFiftyHitLimitWithCooldown() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "PLACEMENT");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b));

        BlockFightMatchData data = allocateData(match);
        MatchTeam teamA = match.getTeams().get(0);

        assertFalse(data.isHitOnCooldown(a, b, 1000L));
        assertTrue(data.isHitOnCooldown(a, b, 1200L));
        assertFalse(data.isHitOnCooldown(a, b, 1500L));

        assertFalse(data.addTeamHits(teamA, 49));
        assertEquals(49, data.getTeamHits(teamA));
        assertEquals(1, data.getHitsRemaining(b));
        assertTrue(data.addTeamHits(teamA, 1));
        assertEquals(50, data.getTeamHits(teamA));
        assertEquals(0, data.getHitsRemaining(b));
    }

    @Test
    public void voidScorersAwardTenHitsInTwoTeamAndPartyFfaModes() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "PLACEMENT");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();

        // 2-team match: self-void (null damager) still credits opposing team
        Match duel = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b));
        BlockFightMatchData duelData = allocateData(duel);
        List<MatchTeam> duelScorers = duelData.resolveVoidScorers(duel.getTeams().get(0), null);
        assertEquals(Collections.singletonList(duel.getTeams().get(1)), duelScorers);

        // 3-team Party FFA: knocked-off credits last damager; unassisted self-void credits all other alive teams
        Match ffa = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b), Collections.singletonList(c));
        BlockFightMatchData ffaData = allocateData(ffa);

        List<MatchTeam> knockedOff = ffaData.resolveVoidScorers(ffa.getTeams().get(0), c);
        assertEquals(Collections.singletonList(ffa.getTeams().get(2)), knockedOff);

        List<MatchTeam> selfVoid = ffaData.resolveVoidScorers(ffa.getTeams().get(0), null);
        assertEquals(Arrays.asList(ffa.getTeams().get(1), ffa.getTeams().get(2)), selfVoid);
    }

    @Test
    public void onlyWeaponsScoreHitsInBlockFight() {
        assertTrue(BlockFightMatchData.isScoringWeapon(new ItemStack(Material.WOOD_SWORD, 1)));
        assertTrue(BlockFightMatchData.isScoringWeapon(new ItemStack(Material.STONE_AXE, 1)));
        assertFalse(BlockFightMatchData.isScoringWeapon(new ItemStack(Material.SHEARS, 1)));
        assertFalse(BlockFightMatchData.isScoringWeapon(new ItemStack(Material.WOOD_PICKAXE, 1)));
        assertFalse(BlockFightMatchData.isScoringWeapon(new ItemStack(Material.WOOL, 64)));
        assertFalse(BlockFightMatchData.isScoringWeapon(null));
    }

    @Test
    public void winningVoidPointPlaysOnceForBothPlayersEvenWithoutCredit() throws Exception {
        try (PostMatchFixture fixture = new PostMatchFixture()) {
            Player winner = fixture.player("Winner", 0);
            Player loser = fixture.player("Loser", 0);
            Player viewer = fixture.player("Viewer", 0);
            Match match = MatchFixtures.match(fixture.kit, MatchContext.GENERIC, false, -1,
                    Collections.singletonList(winner.getUniqueId()), Collections.singletonList(loser.getUniqueId()));
            set(match, "spectators", Collections.singleton(viewer.getUniqueId()));
            BlockFightMatchData data = allocateData(match);

            data.playVoidScore(null, loser, null);
            data.playVoidScore(match.getTeams().get(0), loser, null);
            data.playVoidScore(match.getTeams().get(0), loser, winner.getUniqueId());
            verify(loser, times(3)).playSound(null, Sound.ORB_PICKUP, 10F, 1.2F);
            verify(winner, times(3)).playSound(null, Sound.ORB_PICKUP, 10F, 1.2F);
            verify(viewer).playSound(null, Sound.ORB_PICKUP, 10F, 1.2F);
        }
    }

    @Test
    public void reachingHitLimitEliminatesLoserThroughDeathAndSpectatorPath() throws Exception {
        try (PostMatchFixture f = new PostMatchFixture()) {
            Player alice = f.player("Alice", 0);
            Player bob = f.player("Bob", 0);
            EntityPlayer aliceHandle = allocate(EntityPlayer.class);
            EntityPlayer bobHandle = allocate(EntityPlayer.class);
            when(((CraftPlayer) alice).getHandle()).thenReturn(aliceHandle);
            when(((CraftPlayer) bob).getHandle()).thenReturn(bobHandle);
            when(alice.getActivePotionEffects()).thenReturn(Collections.emptyList());
            when(bob.getActivePotionEffects()).thenReturn(Collections.emptyList());
            when(alice.getMaxHealth()).thenReturn(20.0D);
            when(bob.getMaxHealth()).thenReturn(20.0D);
            PostMatchFixture.field(org.bukkit.plugin.java.JavaPlugin.class, "isEnabled").setBoolean(f.plugin, true);
            f.inventories.get(bob.getUniqueId()).contents[0] = new ItemStack(Material.WOOD_SWORD, 1);

            KitType kit = MatchFixtures.kit();
            set(kit, "id", "PLACEMENT");
            Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                    Collections.singletonList(alice.getUniqueId()),
                    Collections.singletonList(bob.getUniqueId()));
            set(match, "state", MatchState.IN_PROGRESS);
            set(match, "spectators", new HashSet<UUID>());
            set(match, "lastDamagers", new HashMap<UUID, UUID>());
            set(match, "totalHits", new HashMap<UUID, Integer>());
            set(match, "blockedHits", new HashMap<UUID, Integer>());
            set(match, "criticalHits", new HashMap<UUID, Integer>());
            set(match, "longestCombo", new HashMap<UUID, Integer>());
            set(match, "missedPots", new HashMap<UUID, Integer>());
            set(match, "thrownHp", new HashMap<UUID, Double>());
            set(match, "missedHp", new HashMap<UUID, Double>());
            set(match, "thrownDebuffs", new HashMap<UUID, Double>());
            set(match, "missedDebuffs", new HashMap<UUID, Double>());
            set(match, "postMatchPlayers", new HashMap<>());
            set(match, "allPlayers", new HashSet<UUID>());
            f.playing.put(alice.getUniqueId(), match);
            f.playing.put(bob.getUniqueId(), match);

            BlockFightMatchData data = allocateData(match);
            set(match, "blockFightData", data);
            data.addTeamHits(match.getTeams().get(0), data.getHitLimit() - 1);

            assertTrue(data.recordValidHit(alice, bob));

            // Loser must go through normal death + spectator elimination, clearing inventory
            verify(bob).setHealth(0.0D);
            assertFalse("Loser must be marked dead", match.getTeams().get(1).isAlive(bob.getUniqueId()));
            assertTrue("Loser must enter spectator state", match.isSpectator(bob.getUniqueId()));
            assertTrue("Loser inventory must be cleared on defeat", f.inventories.get(bob.getUniqueId()).clears > 0);
            assertEquals(match.getTeams().get(0), match.getWinner());
        }
    }

    private static BlockFightMatchData allocateData(Match match) throws Exception {
        BlockFightMatchData data = allocate(BlockFightMatchData.class);
        set(data, "match", match);
        Map<MatchTeam, Integer> teamHits = new IdentityHashMap<>();
        for (MatchTeam team : match.getTeams()) {
            teamHits.put(team, 0);
        }
        set(data, "teamHits", teamHits);
        set(data, "hitCooldowns", new HashMap<String, Long>());
        set(data, "weaponWarningAt", new HashMap<UUID, Long>());
        return data;
    }
}
