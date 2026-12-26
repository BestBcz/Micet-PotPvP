package eu.revils.revilspvp.kt.util;

import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.util.serialization.ItemStackSerializer;
import net.minecraft.server.v1_7_R4.DispenserRegistry;
import org.bukkit.craftbukkit.libs.com.google.gson.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;

import java.io.File;
import java.io.Reader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.*;

public class LegacyKitPackagingIT {
    @Test
    public void savedKitItemsSurviveReadWriteAndSecondRead() throws Exception {
        Path data = Paths.get(System.getProperty("basedir", ".."), "docs", "MicetPvP.kitTypes.updated.json");
        URL artifact = new File(System.getProperty("packagedPlugin")).toURI().toURL();
        // Run in the packaging JVM so earlier mocked worlds cannot pre-initialize NMS block registries.
        try (URLClassLoader loader = new URLClassLoader(new URL[]{artifact}, getClass().getClassLoader()) {
                 @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                     if (!name.startsWith("eu.revils.revilspvp.kt.") && !name.startsWith("eu.bcz.micetpvp.")) {
                         return super.loadClass(name, resolve);
                     }
                     Class<?> type = findLoadedClass(name);
                     if (type == null) type = findClass(name);
                     if (resolve) resolveClass(type);
                     return type;
                 }
             };
             PostMatchFixture fixture = new PostMatchFixture();
             Reader reader = Files.newBufferedReader(data, StandardCharsets.UTF_8)) {
            DispenserRegistry.b();
            Class.forName("net.minecraft.server.v1_7_R4.Enchantment");
            Class.forName("net.minecraft.server.v1_7_R4.MobEffectList");
            Class<?> plugin = loader.loadClass("eu.bcz.micetpvp.MicetPvP");
            assertSame(loader, plugin.getClassLoader());
            Gson gson = (Gson) plugin.getField("plainGson").get(null);
            int slots = 0;
            for (JsonElement entry : new JsonParser().parse(reader).getAsJsonArray()) {
                JsonObject kit = entry.getAsJsonObject();
                for (String key : new String[]{"defaultArmor", "defaultInventory", "editorItems"}) {
                    if (!kit.has(key) || kit.get(key).isJsonNull()) continue;
                    JsonArray items = kit.get(key).getAsJsonArray();
                    ItemStack[] loaded = gson.fromJson(items, ItemStack[].class);
                    assertEquals(items.size(), loaded.length);
                    for (int i = 0; i < loaded.length; i++) {
                        String label = kit.get("_id") + " " + key + "[" + i + "]";
                        slots++;
                        if (items.get(i).isJsonNull()) {
                            assertNull(label, loaded[i]);
                            continue;
                        }
                        JsonObject saved = items.get(i).getAsJsonObject();
                        ItemStack stack = loaded[i];
                        assertEquals(label, saved.get("id").getAsInt(), stack.getTypeId());
                        assertEquals(label, saved.get("count").getAsInt(), stack.getAmount());
                        assertEquals(label, saved.get(saved.has("damage") ? "damage" : "data").getAsShort(),
                                stack.getDurability());
                        JsonObject serialized = gson.toJsonTree(stack).getAsJsonObject();
                        for (String field : new String[]{"enchants", "name", "lore", "color", "potion-effects"}) {
                            if (saved.has(field)) assertEquals(label + " " + field, saved.get(field), serialized.get(field));
                        }
                        assertEquals(label, serialized, gson.toJsonTree(gson.fromJson(serialized, ItemStack.class)));
                    }
                }
            }
            assertTrue(slots > 0);
            ItemStack sword = ItemUtils.get("276:17");
            sword.addUnsafeEnchantment(Enchantment.DAMAGE_ALL, 3);
            ItemUtils.setDisplayName(sword, "Legacy sword");
            ItemStack mongo = ItemStackSerializer.deserialize(ItemStackSerializer.serialize(sword));
            assertEquals(sword, mongo);
        }
    }
}
