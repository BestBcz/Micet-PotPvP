package eu.revils.revilspvp.kt.util.serialization;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.craftbukkit.libs.com.google.gson.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.potion.PotionEffect;

public final class ItemStackAdapter implements JsonDeserializer<ItemStack>, JsonSerializer<ItemStack> {
    @Override
    public JsonElement serialize(ItemStack item, Type type, JsonSerializationContext context) {
        return serialize(item);
    }

    @Override
    public ItemStack deserialize(JsonElement element, Type type, JsonDeserializationContext context) {
        return deserialize(element);
    }

    public static JsonElement serialize(ItemStack item) {
        if (item == null) item = new ItemStack(Material.AIR);
        JsonObject json = new JsonObject();
        json.addProperty("id", item.getTypeId());
        boolean damageable = item.getType() != Material.AIR && Enchantment.DURABILITY.canEnchantItem(item);
        json.addProperty(damageable ? "damage" : "data", item.getDurability());
        json.addProperty("count", item.getAmount());
        if (item.hasItemMeta()) writeMeta(json, item.getItemMeta());
        Map<Enchantment, Integer> enchants = item.getEnchantments();
        if (!enchants.isEmpty()) json.add("enchants", enchantments(enchants));
        return json;
    }

    private static JsonObject enchantments(Map<Enchantment, Integer> enchants) {
        JsonObject json = new JsonObject();
        enchants.forEach((enchant, level) -> json.addProperty(enchant.getName(), level));
        return json;
    }

    private static void writeMeta(JsonObject json, ItemMeta meta) {
        if (meta.hasDisplayName()) json.addProperty("name", meta.getDisplayName());
        if (meta.hasLore()) json.add("lore", convertStringList(meta.getLore()));
        if (meta instanceof LeatherArmorMeta) {
            json.addProperty("color", ((LeatherArmorMeta) meta).getColor().asRGB());
        } else if (meta instanceof SkullMeta) {
            json.addProperty("skull", ((SkullMeta) meta).getOwner());
        } else if (meta instanceof BookMeta) {
            BookMeta book = (BookMeta) meta;
            json.addProperty("title", book.getTitle());
            json.addProperty("author", book.getAuthor());
            json.add("pages", convertStringList(book.getPages()));
        } else if (meta instanceof PotionMeta) {
            List<PotionEffect> effects = ((PotionMeta) meta).getCustomEffects();
            if (!effects.isEmpty()) json.add("potion-effects", convertPotionEffectList(effects));
        } else if (meta instanceof MapMeta) {
            json.addProperty("scaling", ((MapMeta) meta).isScaling());
        } else if (meta instanceof EnchantmentStorageMeta) {
            json.add("stored-enchants", enchantments(((EnchantmentStorageMeta) meta).getStoredEnchants()));
        }
    }

    public static ItemStack deserialize(JsonElement element) {
        if (element == null || !element.isJsonObject()) return new ItemStack(Material.AIR);
        JsonObject json = element.getAsJsonObject();
        short data = json.has("damage") ? json.get("damage").getAsShort()
                : json.has("data") ? json.get("data").getAsShort() : 0;
        ItemStack item = new ItemStack(json.get("id").getAsInt(), json.get("count").getAsInt(), data);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            readMeta(json, meta);
            item.setItemMeta(meta);
        }
        if (json.has("enchants")) {
            JsonObject enchants = json.get("enchants").getAsJsonObject();
            for (Enchantment enchant : Enchantment.values()) {
                if (enchants.has(enchant.getName())) {
                    item.addUnsafeEnchantment(enchant, enchants.get(enchant.getName()).getAsInt());
                }
            }
        }
        return item;
    }

    private static void readMeta(JsonObject json, ItemMeta meta) {
        if (json.has("name")) meta.setDisplayName(json.get("name").getAsString());
        if (json.has("lore")) meta.setLore(convertStringList(json.get("lore")));
        if (json.has("color") && meta instanceof LeatherArmorMeta) {
            ((LeatherArmorMeta) meta).setColor(Color.fromRGB(json.get("color").getAsInt()));
        } else if (json.has("skull") && meta instanceof SkullMeta) {
            if (!json.get("skull").isJsonNull()) ((SkullMeta) meta).setOwner(json.get("skull").getAsString());
        } else if (json.has("title") && meta instanceof BookMeta) {
            BookMeta book = (BookMeta) meta;
            if (!json.get("title").isJsonNull()) book.setTitle(json.get("title").getAsString());
            if (!json.get("author").isJsonNull()) book.setAuthor(json.get("author").getAsString());
            book.setPages(convertStringList(json.get("pages")));
        } else if (json.has("potion-effects") && meta instanceof PotionMeta) {
            List<PotionEffect> effects = convertPotionEffectList(json.get("potion-effects"));
            if (effects != null) {
                for (PotionEffect effect : effects) ((PotionMeta) meta).addCustomEffect(effect, false);
            }
        } else if (json.has("scaling") && meta instanceof MapMeta) {
            ((MapMeta) meta).setScaling(json.get("scaling").getAsBoolean());
        } else if (json.has("stored-enchants") && meta instanceof EnchantmentStorageMeta) {
            JsonObject stored = json.get("stored-enchants").getAsJsonObject();
            for (Enchantment enchant : Enchantment.values()) {
                if (stored.has(enchant.getName())) {
                    ((EnchantmentStorageMeta) meta).addStoredEnchant(enchant, stored.get(enchant.getName()).getAsInt(), true);
                }
            }
        }
    }

    public static JsonArray convertStringList(Collection<String> strings) {
        JsonArray result = new JsonArray();
        for (String value : strings) result.add(new JsonPrimitive(value));
        return result;
    }

    public static List<String> convertStringList(JsonElement element) {
        List<String> result = new ArrayList<>();
        for (JsonElement value : element.getAsJsonArray()) result.add(value.getAsString());
        return result;
    }

    public static JsonArray convertPotionEffectList(Collection<PotionEffect> effects) {
        JsonArray result = new JsonArray();
        for (PotionEffect effect : effects) result.add(PotionEffectAdapter.toJson(effect));
        return result;
    }

    public static List<PotionEffect> convertPotionEffectList(JsonElement element) {
        if (element == null || !element.isJsonArray()) return null;
        List<PotionEffect> result = new ArrayList<>();
        for (JsonElement value : element.getAsJsonArray()) {
            PotionEffect effect = PotionEffectAdapter.fromJson(value);
            if (effect != null) result.add(effect);
        }
        return result;
    }
}
