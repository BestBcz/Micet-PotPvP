package eu.revils.revilspvp.kt.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

public final class ItemBuilder {
    private final ItemStack item;

    public ItemBuilder(ItemStack item) { this.item = item; }
    public ItemBuilder(Material material) { this(new ItemStack(material)); }
    public ItemBuilder(Material material, int amount) { this(new ItemStack(material, amount)); }

    public static ItemBuilder of(Material material) { return new ItemBuilder(material, 1); }
    public static ItemBuilder of(Material material, int amount) { return new ItemBuilder(material, amount); }
    public static ItemBuilder copyOf(ItemBuilder builder) { return new ItemBuilder(builder.build()); }
    public static ItemBuilder copyOf(ItemStack item) { return new ItemBuilder(item); }

    public ItemBuilder amount(int amount) {
        item.setAmount(amount);
        return this;
    }

    public ItemBuilder data(short data) {
        item.setDurability(data);
        return this;
    }

    public ItemBuilder enchant(Enchantment enchantment, int level) {
        item.addUnsafeEnchantment(enchantment, level);
        return this;
    }

    public ItemBuilder unenchant(Enchantment enchantment) {
        item.removeEnchantment(enchantment);
        return this;
    }

    public ItemBuilder name(String displayName) {
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(displayName == null ? null : ChatColor.translateAlternateColorCodes('&', displayName));
        item.setItemMeta(meta);
        return this;
    }

    public ItemBuilder addToLore(String... parts) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) meta = Bukkit.getItemFactory().getItemMeta(item.getType());
        List<String> lore = meta.getLore();
        if (lore == null) lore = new ArrayList<>();
        for (String part : parts) lore.add(ChatColor.translateAlternateColorCodes('&', part));
        meta.setLore(lore);
        item.setItemMeta(meta);
        return this;
    }

    public ItemBuilder setLore(Collection<String> parts) {
        ItemMeta meta = item.getItemMeta();
        meta.setLore(parts.stream().map(part -> ChatColor.translateAlternateColorCodes('&', part))
                .collect(Collectors.toList()));
        item.setItemMeta(meta);
        return this;
    }

    public ItemBuilder color(Color color) {
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof LeatherArmorMeta)) {
            throw new UnsupportedOperationException("Cannot set color of a non-leather armor item.");
        }
        ((LeatherArmorMeta) meta).setColor(color);
        item.setItemMeta(meta);
        return this;
    }

    public ItemBuilder setUnbreakable(boolean unbreakable) {
        ItemMeta meta = item.getItemMeta();
        meta.spigot().setUnbreakable(unbreakable);
        item.setItemMeta(meta);
        return this;
    }

    public ItemStack build() {
        return item.clone();
    }
}
