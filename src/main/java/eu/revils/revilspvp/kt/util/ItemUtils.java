package eu.revils.revilspvp.kt.util;

import eu.bcz.micetpvp.MicetPvP;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang.WordUtils;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_7_R4.inventory.CraftItemStack;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ItemUtils {
    private static final Map<String, ItemData> NAMES = new HashMap<>();

    static {
        try (InputStream stream = MicetPvP.class.getClassLoader().getResourceAsStream("items.csv");
             BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",");
                NAMES.put(parts[0], new ItemData(Material.getMaterial(Integer.parseInt(parts[1])), Short.parseShort(parts[2])));
            }
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private ItemUtils() {}

    public static void setDisplayName(ItemStack item, String name) {
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
    }

    public static ItemBuilder builder(Material type) {
        return new ItemBuilder(type);
    }

    public static ItemStack get(String input, int amount) {
        ItemStack item = get(input);
        if (item != null) item.setAmount(amount);
        return item;
    }

    public static ItemStack get(String input) {
        String[] parts = input.toLowerCase(Locale.ROOT).replace(" ", "").split(":", -1);
        ItemData data = NAMES.get(parts[0]);
        Material material = NumberUtils.INSTANCE.isInteger(parts[0]) ? Material.getMaterial(Integer.parseInt(parts[0]))
                : data == null ? null : data.material;
        if (material == null) return null;
        short damage = data == null ? 0 : data.data;
        if (parts.length > 1) {
            if (!NumberUtils.INSTANCE.isShort(parts[1])) return null;
            damage = Short.parseShort(parts[1]);
        }
        return new ItemStack(material, 1, damage);
    }

    public static String getName(ItemStack item) {
        String name = CraftItemStack.asNMSCopy(item).getName();
        return name.contains(".") ? WordUtils.capitalize(item.getType().toString().toLowerCase(Locale.ROOT)
                .replace('_', ' ')) : name;
    }

    @Getter
    @RequiredArgsConstructor
    public static final class ItemData {
        private final Material material;
        private final short data;

        public String getName() { return ItemUtils.getName(toItemStack()); }
        public ItemStack toItemStack() { return new ItemStack(material, 1, data); }

        public boolean matches(ItemStack item) {
            return item != null && item.getType() == material && item.getDurability() == data;
        }
    }

    public static final class ItemBuilder {
        private Material type;
        private int amount = 1;
        private short data;
        private String name;
        private List<String> lore = new ArrayList<>();
        private final Map<Enchantment, Integer> enchantments = new HashMap<>();

        public ItemBuilder(Material type) { this.type = type; }
        public ItemBuilder type(Material type) { this.type = type; return this; }
        public ItemBuilder amount(int amount) { this.amount = amount; return this; }
        public ItemBuilder data(short data) { this.data = data; return this; }
        public ItemBuilder name(String name) { this.name = name; return this; }
        public ItemBuilder addLore(String... lines) { Collections.addAll(lore, lines); return this; }
        public ItemBuilder addLore(int index, String line) { lore.set(index, line); return this; }
        public ItemBuilder setLore(List<String> lore) { this.lore = lore; return this; }

        public ItemBuilder enchant(Enchantment enchantment, int level) {
            enchantments.put(enchantment, level);
            return this;
        }

        public ItemBuilder unenchant(Enchantment enchantment) {
            enchantments.remove(enchantment);
            return this;
        }

        public ItemStack build() {
            eu.revils.revilspvp.kt.util.ItemBuilder builder =
                    new eu.revils.revilspvp.kt.util.ItemBuilder(type, amount).data(data).name(name).setLore(lore);
            enchantments.forEach(builder::enchant);
            return builder.build();
        }
    }
}
