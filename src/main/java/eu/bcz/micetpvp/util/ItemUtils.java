package eu.bcz.micetpvp.util;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.Potion;
import org.bukkit.potion.PotionType;

import java.util.function.Predicate;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class ItemUtils {

    /**
     * Checks if a {@link ItemStack} is an instant heal potion (if its type is {@link PotionType#INSTANT_HEAL})
     */
    public static final Predicate<ItemStack> INSTANT_HEAL_POTION_PREDICATE = item -> {
        if (item.getType() != Material.POTION) {
            return false;
        }

        PotionType potionType = Potion.fromItemStack(item).getType();
        return potionType == PotionType.INSTANT_HEAL;
    };

    /**
     * Checks if a {@link ItemStack} is a bowl of mushroom soup (if its type is {@link Material#MUSHROOM_SOUP})
     */
    public static final Predicate<ItemStack> SOUP_PREDICATE = item -> item.getType() == Material.MUSHROOM_SOUP;

    /**
     * Checks if a {@link ItemStack} is a debuff potion
     */
    public static final Predicate<ItemStack> DEBUFF_POTION_PREDICATE = item -> {
        if (item.getType() == Material.POTION) {
            PotionType type = Potion.fromItemStack(item).getType();
            return type == PotionType.WEAKNESS || type == PotionType.SLOWNESS
                || type == PotionType.POISON || type == PotionType.INSTANT_DAMAGE;
        } else {
            return false;
        }
    };

    /**
     * Checks if a {@link ItemStack} is edible (if its type passes {@link Material#isEdible()})
     */
    public static final Predicate<ItemStack> EDIBLE_PREDICATE = item -> item.getType().isEdible();

    /**
     * Returns the number of stacks of items matching the predicate provided.
     *
     * @param items ItemStack array to scan
     * @param predicate The predicate which will be applied to each non-null temStack.
     * @return The amount of ItemStacks which matched the predicate, or 0 if {@code items} was null.
     */
    public static int countStacksMatching(ItemStack[] items, Predicate<ItemStack> predicate) {
        if (items == null) {
            return 0;
        }

        int amountMatching = 0;

        for (ItemStack item : items) {
            if (item != null && predicate.test(item)) {
                amountMatching++;
            }
        }

        return amountMatching;
    }

    /**
     * Creates a deep-copy of an item array, cloning each non-null ItemStack.
     *
     * @param items source item array
     * @return cloned array, or empty array if source is null
     */
    public static ItemStack[] cloneItems(ItemStack[] items) {
        if (items == null) {
            return new ItemStack[0];
        }

        ItemStack[] clone = new ItemStack[items.length];

        for (int i = 0; i < items.length; i++) {
            clone[i] = items[i] == null ? null : items[i].clone();
        }

        return clone;
    }

    /**
     * Identifies the black glass item used by the menu API to fill empty slots.
     *
     * The material and data value alone are not enough because black stained
     * glass can be a legitimate gameplay item. Menu placeholders also have the
     * single-space display name and no lore, which gives us an exact signature
     * for both current placeholders and ones already persisted to MongoDB.
     */
    public static boolean isMenuPlaceholder(ItemStack item) {
        if (item == null || item.getType() != Material.STAINED_GLASS_PANE || item.getDurability() != 15) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();

        return meta != null
                && meta.hasDisplayName()
                && " ".equals(meta.getDisplayName())
                && (!meta.hasLore() || meta.getLore() == null || meta.getLore().isEmpty());
    }

    /**
     * Clones an item array while turning leaked menu placeholders back into
     * empty slots.
     */
    public static ItemStack[] removeMenuPlaceholders(ItemStack[] items) {
        ItemStack[] sanitized = cloneItems(items);

        for (int i = 0; i < sanitized.length; i++) {
            if (isMenuPlaceholder(sanitized[i])) {
                sanitized[i] = null;
            }
        }

        return sanitized;
    }

}
