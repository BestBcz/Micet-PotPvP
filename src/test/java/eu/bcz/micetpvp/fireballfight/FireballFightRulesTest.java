package eu.bcz.micetpvp.fireballfight;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FireballFightRulesTest {

    @Test
    public void kitTypeRecognizesFireballFightAliasesOnly() throws Exception {
        for (String id : Arrays.asList("FireballFight", "fireball_fight", "fireball-fight", "FBF", "fbf")) {
            KitType kit = allocate(KitType.class);
            set(kit, "id", id);
            assertTrue(id, kit.isFireballFight());
            assertFalse(id, kit.isBedFight());
            assertFalse(id, kit.isBlockFight());
        }

        KitType bedFight = allocate(KitType.class);
        set(bedFight, "id", "BedFight");
        assertFalse(bedFight.isFireballFight());
        assertTrue(bedFight.isBedFight());
    }

    @Test
    public void fireballCooldownAndDamageRulesPreventFriendlyFireAndCapSelfDamage() {
        Map<UUID, Long> cooldowns = new HashMap<>();
        UUID shooter = UUID.randomUUID();
        assertFalse(ExplosiveCombatHelper.isOnFireballCooldown(cooldowns, shooter, 10, 1000L));
        cooldowns.put(shooter, 1000L);
        assertTrue(ExplosiveCombatHelper.isOnFireballCooldown(cooldowns, shooter, 10, 1499L));
        assertFalse(ExplosiveCombatHelper.isOnFireballCooldown(cooldowns, shooter, 10, 1500L));

        assertEquals(1.5D, ExplosiveCombatHelper.resolveDamage(true, false, 1.5D, 4.0D), 1e-6);
        assertEquals(0.0D, ExplosiveCombatHelper.resolveDamage(false, true, 1.5D, 4.0D), 1e-6);
        assertEquals(4.0D, ExplosiveCombatHelper.resolveDamage(false, false, 1.5D, 4.0D), 1e-6);
    }

    @Test
    public void fireballJumpKnockbackLiftsUpwardAndPushesAwayFromOrigin() {
        World world = mock(World.class);
        Location origin = new Location(world, 0.0D, 64.0D, 0.0D);
        Location target = new Location(world, 1.0D, 65.0D, 0.0D);
        Vector kb = ExplosiveCombatHelper.computeKnockbackVector(origin, target, 1.35D, 1.05D, 4.2D);
        assertTrue("Expected positive X push away from blast", kb.getX() > 0.3D);
        assertTrue("Expected upward vertical boost for fireball jump", kb.getY() >= 0.45D);
    }

    @Test
    public void explosionWhitelistBreaksPlacedAndOriginalDefenceNeverBedOrNativeTerrain() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "FireballFight");
        UUID aliceId = UUID.randomUUID();
        UUID bobId = UUID.randomUUID();
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(aliceId), Collections.singletonList(bobId));
        Set<BlockVector> placed = new HashSet<>();
        set(match, "placedBlocks", placed);

        FireballFightMatchData data = allocate(FireballFightMatchData.class);
        set(data, "match", match);
        Map<BlockVector, MatchTeam> bedOwners = new HashMap<>();
        Set<BlockVector> originalDefence = new HashSet<>();
        set(data, "bedOwners", bedOwners);
        set(data, "originalDefenceBlocks", originalDefence);

        Block bedBlock = mockBlock(Material.BED_BLOCK, 10, 64, 10);
        Block defenceBlock = mockBlock(Material.ENDER_STONE, 10, 65, 10);
        Block placedWool = mockBlock(Material.WOOL, 15, 64, 10);
        Block nativeStone = mockBlock(Material.STONE, 20, 63, 10);

        bedOwners.put(new BlockVector(10, 64, 10), match.getTeams().get(0));
        originalDefence.add(new BlockVector(10, 65, 10));
        placed.add(new BlockVector(15, 64, 10));

        assertFalse("Bed must never be exploded", data.canExplosionBreak(bedBlock));
        assertTrue("Original bed defence may be exploded", data.canExplosionBreak(defenceBlock));
        assertTrue("Placed blocks may be exploded", data.canExplosionBreak(placedWool));
        assertFalse("Native island terrain must never be exploded", data.canExplosionBreak(nativeStone));

        List<Block> exploded = new ArrayList<>(Arrays.asList(bedBlock, defenceBlock, placedWool, nativeStone));
        ExplosiveCombatHelper.filterExplodedBlocks(exploded, data::canExplosionBreak);
        assertEquals(Arrays.asList(defenceBlock, placedWool), exploded);
    }

    @Test
    public void finalDeathReflectsTeamBedStatus() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "FireballFight");
        UUID aliceId = UUID.randomUUID();
        UUID bobId = UUID.randomUUID();
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(aliceId), Collections.singletonList(bobId));

        FireballFightMatchData data = allocate(FireballFightMatchData.class);
        set(data, "match", match);
        Map<MatchTeam, Boolean> bedsAlive = new IdentityHashMap<>();
        bedsAlive.put(match.getTeams().get(0), true);
        bedsAlive.put(match.getTeams().get(1), false);
        set(data, "bedsAlive", bedsAlive);

        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(aliceId);
        Player bob = mock(Player.class);
        when(bob.getUniqueId()).thenReturn(bobId);

        assertFalse(data.isFinalDeath(alice));
        assertTrue(data.isFinalDeath(bob));
    }

    private static Block mockBlock(Material material, int x, int y, int z) {
        World world = mock(World.class);
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(material);
        when(block.getX()).thenReturn(x);
        when(block.getY()).thenReturn(y);
        when(block.getZ()).thenReturn(z);
        when(block.getLocation()).thenReturn(new Location(world, x, y, z));
        return block;
    }
}
