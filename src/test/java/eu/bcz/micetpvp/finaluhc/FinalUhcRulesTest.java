package eu.bcz.micetpvp.finaluhc;

import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.listener.GoldenHeadListener;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.Test;

import java.util.Arrays;

import static eu.bcz.micetpvp.testutil.MatchFixtures.allocate;
import static eu.bcz.micetpvp.testutil.MatchFixtures.set;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FinalUhcRulesTest {

    @Test
    public void kitTypeRecognizesFinalUhcAliases() throws Exception {
        for (String id : Arrays.asList("FinalUHC", "final_uhc", "final-uhc", "FINALUHC")) {
            KitType kit = allocate(KitType.class);
            set(kit, "id", id);
            assertTrue(id, kit.isFinalUhc());
            assertFalse(id, kit.isSkyWars());
        }
    }

    @Test
    public void goldenHeadMatchesBothPlainGoldAndBoldGoldFormats() {
        ItemStack mmcHead = mockNamedApple(ChatColor.GOLD + "Golden Head");
        ItemStack buildUhcHead = mockNamedApple(ChatColor.GOLD.toString() + ChatColor.BOLD + "Golden Head");
        ItemStack plainApple = mock(ItemStack.class);
        when(plainApple.getType()).thenReturn(Material.GOLDEN_APPLE);
        when(plainApple.hasItemMeta()).thenReturn(false);

        assertTrue(GoldenHeadListener.matches(mmcHead));
        assertTrue(GoldenHeadListener.matches(buildUhcHead));
        assertFalse(GoldenHeadListener.matches(plainApple));
    }

    @Test
    public void finalUhcStrictlyUsesFinalUhcOnlyMapsAndNeverSharesBuildUhcMaps() throws Exception {
        KitType finalUhc = allocate(KitType.class);
        set(finalUhc, "id", "FinalUHC");
        KitType buildUhc = allocate(KitType.class);
        set(buildUhc, "id", "BUILDUHC");

        ArenaSchematic finalMap = new ArenaSchematic("FinalArena");
        finalMap.setEnabled(true);
        finalMap.setFinalUhcOnly(true);

        ArenaSchematic buildMap = new ArenaSchematic("BuildArena");
        buildMap.setEnabled(true);
        buildMap.setBuildUHCOnly(true);

        ArenaSchematic genericMap = new ArenaSchematic("GenericArena");
        genericMap.setEnabled(true);

        assertTrue(MatchHandler.canUseSchematic(finalUhc, finalMap));
        assertFalse("FinalUHC must not reuse BuildUHC maps", MatchHandler.canUseSchematic(finalUhc, buildMap));
        assertFalse(MatchHandler.canUseSchematic(finalUhc, genericMap));

        assertFalse("BuildUHC must not pull exclusive FinalUHC maps", MatchHandler.canUseSchematic(buildUhc, finalMap));
        assertTrue(MatchHandler.canUseSchematic(buildUhc, buildMap));
    }

    private static ItemStack mockNamedApple(String name) {
        ItemMeta meta = mock(ItemMeta.class);
        when(meta.hasDisplayName()).thenReturn(true);
        when(meta.getDisplayName()).thenReturn(name);
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(Material.GOLDEN_APPLE);
        when(stack.hasItemMeta()).thenReturn(true);
        when(stack.getItemMeta()).thenReturn(meta);
        return stack;
    }
}
