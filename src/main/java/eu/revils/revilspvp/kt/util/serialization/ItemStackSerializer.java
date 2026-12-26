package eu.revils.revilspvp.kt.util.serialization;

import com.mongodb.BasicDBList;
import com.mongodb.BasicDBObject;
import java.util.ArrayList;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ItemStackSerializer {
    private ItemStackSerializer() {}

    public static BasicDBObject serialize(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return new BasicDBObject("type", "AIR").append("amount", 1).append("data", 0);
        }
        BasicDBObject json = new BasicDBObject("type", item.getType().toString())
                .append("amount", item.getAmount()).append("data", item.getDurability());
        BasicDBList enchants = new BasicDBList();
        item.getEnchantments().forEach((enchant, level) ->
                enchants.add(new BasicDBObject("enchantment", enchant.getName()).append("level", level)));
        if (!enchants.isEmpty()) json.append("enchants", enchants);
        if (item.hasItemMeta()) json.append("meta", new BasicDBObject("displayName", item.getItemMeta().getDisplayName()));
        return json;
    }

    public static ItemStack deserialize(BasicDBObject json) {
        if (json == null || json.isEmpty()) return new ItemStack(Material.AIR);
        Material type = Material.valueOf(json.getString("type"));
        ItemStack item = new ItemStack(type, json.getInt("amount"), Short.parseShort(json.getString("data")));
        if (json.containsField("enchants")) {
            for (Object entry : (BasicDBList) json.get("enchants")) {
                BasicDBObject enchant = (BasicDBObject) entry;
                item.addUnsafeEnchantment(Enchantment.getByName(enchant.getString("enchantment")), enchant.getInt("level"));
            }
        }
        if (json.containsField("meta")) {
            BasicDBObject values = (BasicDBObject) json.get("meta");
            ItemMeta meta = item.getItemMeta();
            if (values.containsField("displayName")) meta.setDisplayName(values.getString("displayName"));
            if (values.containsField("lore")) meta.setLore(new ArrayList<>());
            item.setItemMeta(meta);
        }
        return item;
    }
}
