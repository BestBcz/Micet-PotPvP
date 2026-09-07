package eu.bcz.micetpvp.postmatchinv;

import eu.bcz.micetpvp.BukkitTestSupport;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.util.FancyPlayerInventory;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.craftbukkit.libs.com.google.gson.JsonObject;
import org.junit.BeforeClass;
import org.junit.Test;
import java.util.Arrays;
import java.util.UUID;
import static org.junit.Assert.*;

public class SnapshotTest {
    @BeforeClass public static void setup() { BukkitTestSupport.initialize(); }

    @Test public void serializedSnapshotPreservesItemsStatsAndHealingWithoutLoadedKitOrPlayer() {
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD, 1, (short) 42);
        ItemMeta meta = sword.getItemMeta();
        meta.setDisplayName("Saved sword");
        meta.setLore(Arrays.asList("saved lore", "second line"));
        sword.setItemMeta(meta);
        sword.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.DAMAGE_ALL, 3);
        ItemStack[] inventory = new ItemStack[36];
        inventory[0] = sword;
        inventory[8] = new ItemStack(Material.POTION, 1, (short) 16421);
        JsonObject data = new JsonObject();
        data.addProperty("playerUuid", UUID.randomUUID().toString());
        data.addProperty("lastUsername", "OfflineBot");
        data.addProperty("kitType", "REMOVED_KIT");
        data.addProperty("healingMethodUsed", "POTIONS");
        data.addProperty("health", 5.5D);
        data.addProperty("criticalHits", 17);
        data.addProperty("totalHits", 39);
        data.addProperty("blockedHits", 8);
        data.addProperty("thrownHp", 12D);
        data.addProperty("missedHp", 2.5D);
        data.add("inventory", MicetPvP.getGson().toJsonTree(inventory));
        data.add("armor", MicetPvP.getGson().toJsonTree(new ItemStack[4]));
        data.add("potionEffects", MicetPvP.getGson().toJsonTree(Arrays.asList(
                new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 321, 1))));
        PostMatchPlayer snapshot = MicetPvP.getGson().fromJson(data, PostMatchPlayer.class);
        String saved = MicetPvP.getGson().toJson(snapshot);
        PostMatchPlayer restored = MicetPvP.getGson().fromJson(saved, PostMatchPlayer.class);
        assertEquals("OfflineBot", restored.getLastUsername());
        assertEquals("REMOVED_KIT", restored.getKitId());
        assertEquals(HealingMethod.POTIONS, restored.getHealingMethodUsed());
        assertEquals(17, restored.getCriticalHits());
        assertEquals(39, restored.getTotalHits());
        assertEquals(8, restored.getBlockedHits());
        assertEquals(5.5D, restored.getHealth(), 0D);
        assertEquals(2.5D, restored.getMissedHp(), 0D);
        assertEquals(org.bukkit.potion.PotionEffectType.SPEED, restored.getPotionEffects().get(0).getType());
        assertEquals(321, restored.getPotionEffects().get(0).getDuration());
        assertArrayEquals(inventory, restored.getInventory());
        restored.getInventory()[0].setDurability((short) 0);
        assertEquals(42, restored.getInventory()[0].getDurability());
    }

    @Test public void liveInventoryLayoutUsesFreshClonesAndCorrectArmorAndHotbarSlots() {
        ItemStack[] contents = new ItemStack[36];
        ItemStack[] armor = {new ItemStack(Material.DIAMOND_BOOTS), new ItemStack(Material.DIAMOND_LEGGINGS),
                new ItemStack(Material.DIAMOND_CHESTPLATE), new ItemStack(Material.DIAMOND_HELMET)};
        contents[0] = new ItemStack(Material.DIAMOND_SWORD);
        contents[9] = new ItemStack(Material.POTION, 3, (short) 16421);
        contents[35] = new ItemStack(Material.ENDER_PEARL, 16);
        ItemStack[] first = FancyPlayerInventory.layout(contents, armor);
        assertEquals(Material.DIAMOND_HELMET, first[0].getType());
        assertEquals(Material.DIAMOND_BOOTS, first[3].getType());
        assertNull(first[4]);
        assertEquals(Material.DIAMOND_SWORD, first[36].getType());
        assertEquals(3, first[9].getAmount());
        assertEquals(16, first[35].getAmount());
        assertNotSame(contents[9], first[9]);
        contents[9].setAmount(2);
        contents[0] = new ItemStack(Material.BOW);
        ItemStack[] second = FancyPlayerInventory.layout(contents, armor);
        assertEquals(3, first[9].getAmount());
        assertEquals(2, second[9].getAmount());
        assertEquals(Material.BOW, second[36].getType());
    }
}
