package eu.revils.revilspvp.kt.util;

import eu.revils.revilspvp.kt.util.serialization.VectorAdapter;
import org.bukkit.Material;
import org.bukkit.craftbukkit.libs.com.google.gson.JsonNull;
import org.bukkit.util.Vector;
import org.junit.Test;

import static org.junit.Assert.*;

public class LegacyKitDataTest {
    @Test
    public void aliasesAndNumericItemIdsKeepTheSameData() {
        assertEquals(Material.ENDER_PEARL, ItemUtils.get("Ender Pearl").getType());
        assertEquals(14, ItemUtils.get("red wool").getDurability());
        assertEquals(7, ItemUtils.get("wool:7").getDurability());
        assertEquals(12, ItemUtils.get("35:7", 12).getAmount());
        assertNull(ItemUtils.get("wool:"));
        assertNull(ItemUtils.get("wool:65536"));
    }

    @Test
    public void vectorCoordinatesKeepFractionsAndSigns() {
        Vector original = new Vector(0.125, -0.75, 12345.625);
        assertEquals(original, VectorAdapter.fromJson(VectorAdapter.toJson(original)));
        assertNull(VectorAdapter.fromJson(JsonNull.INSTANCE));
    }
}
