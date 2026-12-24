package eu.bcz.micetpvp.emeraldrush;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchContext;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.testutil.MatchFixtures;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.BlockVector;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class EmeraldRushStateTest {

    private Object previousServer;

    @Before
    public void setUpServer() throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        previousServer = serverField.get(null);
        serverField.set(null, mock(Server.class));
    }

    @After
    public void tearDownServer() throws Exception {
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        serverField.set(null, previousServer);
    }

    @Test
    public void kitTypeRecognizesEmeraldRushAliases() throws Exception {
        for (String id : Arrays.asList("EmeraldRush", "emerald_rush", "emerald-rush")) {
            KitType kit = allocate(KitType.class);
            set(kit, "id", id);
            assertTrue(id, kit.isEmeraldRush());
            assertFalse(id, kit.isBedFight());
        }
    }

    @Test
    public void livesDrainOnDeathAndLifeBlockDestructionRespectsCooldown() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "EmeraldRush");
        UUID blueId = UUID.randomUUID();
        UUID redId = UUID.randomUUID();
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(blueId), Collections.singletonList(redId));

        EmeraldRushMatchData data = allocateData(match, 2);
        MatchTeam blue = match.getTeams().get(0);
        MatchTeam red = match.getTeams().get(1);

        // At 2 lives: 1 spendable respawn, not final life
        assertEquals(1, data.getSpendableRespawns(blue));
        assertFalse(data.isFinalLife(blue));

        // First death consumes life 2 -> 1 (non-final, now on final active life)
        assertFalse(data.consumeLifeForDeath(blue));
        assertEquals(1, data.getLives(blue));
        assertEquals(0, data.getSpendableRespawns(blue));
        assertTrue(data.isFinalLife(blue));

        // Second death while at 1 life is final elimination -> 0 lives
        assertTrue(data.consumeLifeForDeath(blue));
        assertEquals(0, data.getLives(blue));

        // Life block break removes 1 life and starts cooldown preventing instant double break
        Player breaker = mock(Player.class);
        when(breaker.getUniqueId()).thenReturn(blueId);
        when(breaker.getName()).thenReturn("Alice");

        assertTrue(data.destroyLifeBlock(breaker, red));
        assertEquals(1, data.getLives(red));
        assertTrue(data.isLifeBlockOnCooldown(red));
        assertFalse("Second break during respawn cooldown must be rejected", data.destroyLifeBlock(breaker, red));
    }

    @Test
    public void shopSpendsEmeraldsFirstPreservesFinalLifeAndEnforcesTimedUnlocks() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "EmeraldRush");
        UUID blueId = UUID.randomUUID();
        UUID redId = UUID.randomUUID();
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(blueId), Collections.singletonList(redId));

        EmeraldRushMatchData data = allocateData(match, 5); // 4 spendable respawns + 1 active life
        MatchTeam blue = match.getTeams().get(0);

        ItemStack[] contents = new ItemStack[36];
        contents[0] = new ItemStack(Material.EMERALD, 3);
        PlayerInventory inv = mock(PlayerInventory.class);
        when(inv.getContents()).thenReturn(contents);
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(blueId);
        when(alice.getInventory()).thenReturn(inv);
        when(alice.getLocation()).thenReturn(new Location(mock(World.class), 0, 64, 0));

        // Default armor tier starts at IRON (matching MMC starter kit)
        assertEquals(EmeraldRushMatchData.ArmorTier.IRON, data.getArmorTier(alice));

        // Timed unlock: right at match start, Ender Pearl (30s) & Invisibility/Damage (20s) are locked
        data.setMatchStartMillis(System.currentTimeMillis());
        assertTrue(data.getUnlockRemainingSeconds(EmeraldRushShopItem.ENDER_PEARL) > 0);
        assertFalse(data.canAfford(alice, EmeraldRushShopItem.ENDER_PEARL));
        assertTrue(data.getUnlockRemainingSeconds(EmeraldRushShopItem.DAMAGE_POTION) > 0);
        assertTrue(data.getUnlockRemainingSeconds(EmeraldRushShopItem.INVISIBILITY_POTION) > 0);

        // After 35 seconds all timed items are unlocked
        data.setMatchStartMillis(System.currentTimeMillis() - 35_000L);
        assertEquals(0, data.getUnlockRemainingSeconds(EmeraldRushShopItem.ENDER_PEARL));
        assertTrue(data.canAfford(alice, EmeraldRushShopItem.ENDER_PEARL));

        // Buying power = 3 emeralds + 4 spendable respawns = 7
        assertEquals(7, data.getTotalBuyingPower(alice, blue));

        // Purchase cost 2: spends 2 emeralds FIRST, respawns untouched (5 lives, 1 emerald left)
        assertTrue(data.deductCost(alice, blue, 2));
        assertEquals(1, data.countInventoryEmeralds(alice));
        assertEquals(5, data.getLives(blue));

        // Purchase cost 5: spends remaining 1 emerald + 4 respawns -> stops at 1 active life
        assertTrue(data.deductCost(alice, blue, 5));
        assertEquals(0, data.countInventoryEmeralds(alice));
        assertEquals(1, data.getLives(blue));
        assertEquals(0, data.getSpendableRespawns(blue));

        // Cannot spend the final active life in the shop
        assertFalse(data.deductCost(alice, blue, 1));
        assertEquals(1, data.getLives(blue));

        // Upgrading to Diamond prevents re-buying Diamond Armor
        data.setArmorTier(alice, EmeraldRushMatchData.ArmorTier.DIAMOND);
        contents[0] = new ItemStack(Material.EMERALD, 10);
        assertFalse(data.canAfford(alice, EmeraldRushShopItem.DIAMOND_ARMOR));
    }

    @Test
    public void explosionsNeverDestroyLifeBlocksOrNativeTerrain() throws Exception {
        KitType kit = MatchFixtures.kit();
        set(kit, "id", "EmeraldRush");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Match match = MatchFixtures.match(kit, MatchContext.GENERIC, false, -1,
                Collections.singletonList(a), Collections.singletonList(b));
        Set<BlockVector> placed = new HashSet<>();
        set(match, "placedBlocks", placed);

        EmeraldRushMatchData data = allocateData(match, 8);
        Map<BlockVector, MatchTeam> owners = new HashMap<>();
        owners.put(new BlockVector(0, 64, 0), match.getTeams().get(0));
        set(data, "lifeBlockOwners", owners);

        Block lifeBlock = mockBlock(Material.EMERALD_BLOCK, 0, 64, 0);
        Block placedWool = mockBlock(Material.WOOL, 5, 64, 0);
        Block nativeStone = mockBlock(Material.STONE, 6, 63, 0);
        placed.add(new BlockVector(5, 64, 0));

        assertFalse(data.canExplosionBreak(lifeBlock));
        assertTrue(data.canExplosionBreak(placedWool));
        assertFalse(data.canExplosionBreak(nativeStone));
    }

    private static EmeraldRushMatchData allocateData(Match match, int lives) throws Exception {
        EmeraldRushMatchData data = allocate(EmeraldRushMatchData.class);
        set(data, "match", match);
        Map<MatchTeam, Integer> teamLives = new IdentityHashMap<>();
        for (MatchTeam team : match.getTeams()) {
            teamLives.put(team, lives);
        }
        set(data, "teamLives", teamLives);
        set(data, "teamLifeBlocks", new IdentityHashMap<>());
        set(data, "lifeBlockOwners", new HashMap<>());
        set(data, "lifeBlockRespawnAtMillis", new IdentityHashMap<>());
        set(data, "lifeBlockHolograms", new IdentityHashMap<>());
        set(data, "armorTiers", new HashMap<>());
        set(data, "respawning", new HashSet<>());
        set(match, "spectators", new HashSet<>());
        return data;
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
