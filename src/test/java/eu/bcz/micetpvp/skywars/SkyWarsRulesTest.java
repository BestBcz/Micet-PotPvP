package eu.bcz.micetpvp.skywars;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class SkyWarsRulesTest {

    @Test
    public void kitTypeRecognizesSkyWarsAndAllowsBuildingAndIslandBreakingExceptBedrock() throws Exception {
        for (String id : Arrays.asList("SkyWars", "sky_wars", "sky-wars")) {
            KitType kit = allocate(KitType.class);
            set(kit, "id", id);
            assertTrue(id, kit.isSkyWars());
            assertFalse(id, kit.isBedFight());
            assertFalse(id, kit.isBlockFight());
        }

        KitType skyWars = MatchFixtures.kit();
        set(skyWars, "id", "SkyWars");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Match match = MatchFixtures.match(skyWars, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b));
        set(match, "placedBlocks", new HashSet<>());

        assertTrue(match.allowsBuilding());

        Block stone = mock(Block.class);
        when(stone.getType()).thenReturn(Material.STONE);
        Block bedrock = mock(Block.class);
        when(bedrock.getType()).thenReturn(Material.BEDROCK);

        assertTrue(match.canBeBroken(stone));
        assertFalse(match.canBeBroken(bedrock));
    }

    @Test
    public void voidThresholdIsFifteenBlocksBelowSpawn() throws Exception {
        KitType skyWars = MatchFixtures.kit();
        set(skyWars, "id", "SkyWars");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Match match = MatchFixtures.match(skyWars, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b));

        SkyWarsMatchData data = allocate(SkyWarsMatchData.class);
        set(data, "match", match);
        set(data, "lowestSpawnY", 80);
        Map<MatchTeam, Location> spawns = new IdentityHashMap<>();
        spawns.put(match.getTeams().get(0), new Location(mock(World.class), 0, 80, 0));
        set(data, "teamSpawns", spawns);

        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(a);
        assertEquals(65, data.getVoidY(alice));
    }
}
