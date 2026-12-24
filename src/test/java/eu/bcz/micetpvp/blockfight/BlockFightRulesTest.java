package eu.bcz.micetpvp.blockfight;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;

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
