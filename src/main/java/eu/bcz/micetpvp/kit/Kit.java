package eu.bcz.micetpvp.kit;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.util.ItemUtils;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;

import java.util.List;
import java.util.Locale;

import lombok.Getter;
import lombok.Setter;

public final class Kit {

    @Getter @Setter private String name;
    @Getter @Setter private int slot; // starts at 1, not 0
    @Getter @Setter private KitType type;
    @Getter private ItemStack[] inventoryContents;

    public static Kit ofDefaultKitCustomName(KitType kitType, String name) {
        return ofDefaultKit(kitType, name, 0);
    }

    public static Kit ofDefaultKit(KitType kitType) {
        return ofDefaultKit(kitType, "Default Kit", 0);
    }

    public static Kit ofDefaultKit(KitType kitType, String name, int slot) {
        Kit kit = new Kit();

        kit.setName(name);
        kit.setType(kitType);
        kit.setSlot(slot);
        kit.setInventoryContents(ItemUtils.cloneItems(kitType.getDefaultInventory()));

        return kit;
    }

    public void setInventoryContents(ItemStack[] inventoryContents) {
        this.inventoryContents = ItemUtils.removeMenuPlaceholders(inventoryContents);
    }

    public void apply(Player player) {
        PatchedPlayerUtils.resetInventory(player);

        if (type == null) {
            return;
        }

        ItemStack[] armorContents = ItemUtils.cloneItems(type.getDefaultArmor());
        ItemStack[] contents = ItemUtils.cloneItems(inventoryContents);

        if (type.getId().toUpperCase(Locale.ROOT).contains("BOXING")
                || type.isBlockFight()
                || type.isTopFight()
                || type.isFireballFight()
                || type.isEmeraldRush()) {
            makeDamageableItemsUnbreakable(armorContents);
            makeDamageableItemsUnbreakable(contents);
        }

        // we don't let players actually customize their armor, we just apply default
        player.getInventory().setArmorContents(armorContents);
        player.getInventory().setContents(contents);

        List<PotionEffect> defaultPotionEffects = type.getDefaultPotionEffects();
        if (defaultPotionEffects != null) {
            for (PotionEffect potionEffect : defaultPotionEffects) {
                if (potionEffect != null) {
                    player.addPotionEffect(potionEffect, true);
                }
            }
        }

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);
    }

    private static void makeDamageableItemsUnbreakable(ItemStack[] items) {
        for (ItemStack item : items) {
            if (item == null || item.getType().getMaxDurability() <= 0) {
                continue;
            }

            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.spigot().setUnbreakable(true);
                item.setItemMeta(meta);
            }
        }
    }

    public int countHeals() {
        return ItemUtils.countStacksMatching(inventoryContents, ItemUtils.INSTANT_HEAL_POTION_PREDICATE);
    }

    public int countDebuffs() {
        return ItemUtils.countStacksMatching(inventoryContents, ItemUtils.DEBUFF_POTION_PREDICATE);
    }

    public int countFood() {
        return ItemUtils.countStacksMatching(inventoryContents, ItemUtils.EDIBLE_PREDICATE);
    }

    public int countPearls() {
        return ItemUtils.countStacksMatching(inventoryContents, v -> v.getType() == Material.ENDER_PEARL);
    }

    // we use this method instead of .toSelectableBook().isSimilar()
    // to avoid the slight performance overhead of constructing
    // that itemstack every time
    public boolean isSelectionItem(ItemStack itemStack) {
        if (itemStack.getType() != Material.ENCHANTED_BOOK) {
            return false;
        }

        ItemMeta meta = itemStack.getItemMeta();
        return meta.hasDisplayName() && meta.getDisplayName().equals(ChatColor.YELLOW.toString() + ChatColor.BOLD + name);
    }

    public ItemStack createSelectionItem() {
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta itemMeta = item.getItemMeta();

        itemMeta.setDisplayName(ChatColor.YELLOW.toString() + ChatColor.BOLD + name);

        item.setItemMeta(itemMeta);
        return item;
    }

}
