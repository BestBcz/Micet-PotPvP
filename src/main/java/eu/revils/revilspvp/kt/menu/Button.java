package eu.revils.revilspvp.kt.menu;

import eu.revils.revilspvp.kt.util.SoundCompat;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.commons.lang.StringUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public abstract class Button {
    public static final String BAR = "&7&m" + StringUtils.repeat("-", 32);

    public static Button placeholder(Material material, byte data, String... title) {
        return placeholder(material, data, String.join(" ", title));
    }

    public static Button placeholder(Material material) {
        return placeholder(material, " ");
    }

    public static Button placeholder(Material material, String title) {
        return placeholder(material, (byte) 0, title);
    }

    public static Button placeholder(Material material, byte data, String title) {
        return new Button() {
            @Override public String getName(Player player) { return title; }
            @Override public Material getMaterial(Player player) { return material; }
            @Override public byte getDamageValue(Player player) { return data; }
        };
    }

    public static Button fromItem(ItemStack item) {
        return new ItemButton(item);
    }

    public static void playFail(Player player) { SoundCompat.FAILED_CLICK.playSound(player); }
    public static void playSuccess(Player player) { SoundCompat.SUCCESSFUL_CLICK.playSound(player); }
    public static void playNeutral(Player player) { SoundCompat.NEUTRAL_CLICK.playSound(player); }

    public String getName(Player player) { return ""; }
    public List<String> getDescription(Player player) { return Collections.emptyList(); }
    public Material getMaterial(Player player) { return Material.AIR; }
    public byte getDamageValue(Player player) { return 0; }
    public int getAmount(Player player) { return 1; }

    public ItemMeta applyMetadata(Player player, ItemMeta itemMeta) {
        return null;
    }

    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {}

    public boolean shouldCancel(Player player, int slot, ClickType clickType) {
        return true;
    }

    public ItemStack getButtonItem(Player player) {
        Material type = getMaterial(player);
        ItemStack item = new ItemStack(type == null ? Material.AIR : type, getAmount(player), getDamageValue(player));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String name = getName(player);
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name == null ? " " : name));
            meta.setLore(getDescription(player).stream()
                    .map(line -> ChatColor.translateAlternateColorCodes('&', line)).collect(Collectors.toList()));
            ItemMeta applied = applyMetadata(player, meta);
            item.setItemMeta(applied == null ? meta : applied);
        }
        return item;
    }
}
