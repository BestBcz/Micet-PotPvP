package eu.bcz.micetpvp.postmatchinv.menu;

import eu.revils.revilspvp.kt.menu.Button;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;
import static org.junit.Assert.*;

public class ItemButtonTest {
    static Player viewer() {
        return org.mockito.Mockito.mock(Player.class);
    }
    @Test public void inventoryAndArmorItemsAreDisplayedUnchanged() throws Exception {
        Player player = viewer();
        for (Material material : new Material[]{Material.DIAMOND_SWORD, Material.DIAMOND_HELMET}) {
            ItemStack original = new ItemStack(material);
            assertSame(original, Button.fromItem(original).getButtonItem(player));
        }
    }
    @Test public void emptyInventoryAndArmorSlotsDisplayAir() throws Exception {
        assertEquals(Material.AIR, Button.fromItem(null).getButtonItem(viewer()).getType());
    }
}
