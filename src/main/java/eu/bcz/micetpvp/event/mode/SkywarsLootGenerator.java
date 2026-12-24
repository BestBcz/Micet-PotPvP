package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventConfig;
import eu.bcz.micetpvp.event.EventConfig.LootEntry;
import eu.bcz.micetpvp.event.EventConfig.LootTier;
import eu.bcz.micetpvp.event.EventConfig.LootTierPool;
import eu.bcz.micetpvp.event.EventConfig.SkywarsTypeConfig;
import org.bukkit.Location;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Generates tiered Skywars chest loot from standalone events.yml pools.
 */
public final class SkywarsLootGenerator {

    private SkywarsLootGenerator() {
    }

    public static LootTier resolveTier(Location chestLocation, List<Location> eventSpawns,
                                       double buffedDistance, double godlyDistance) {
        if (chestLocation == null || eventSpawns == null || eventSpawns.isEmpty()) {
            return LootTier.NORMAL;
        }
        double closest = Double.MAX_VALUE;
        for (Location spawn : eventSpawns) {
            if (spawn == null) {
                continue;
            }
            double dx = spawn.getX() - chestLocation.getX();
            double dz = spawn.getZ() - chestLocation.getZ();
            double dist = Math.hypot(dx, dz);
            if (dist < closest) {
                closest = dist;
            }
        }
        if (closest == Double.MAX_VALUE) {
            return LootTier.NORMAL;
        }
        if (closest >= godlyDistance) {
            return LootTier.GODLY;
        }
        if (closest >= buffedDistance) {
            return LootTier.BUFFED;
        }
        return LootTier.NORMAL;
    }

    public static List<ItemStack> generate(Player opener, SkywarsTypeConfig typeConfig,
                                           LootTier tier, Random random) {
        if (typeConfig == null) {
            return Collections.emptyList();
        }
        LootTierPool pool = typeConfig.getPool(tier);
        List<ItemStack> weapons = materialize(pool.getWeapons(), random);
        List<ItemStack> armor = materialize(pool.getArmor(), random);
        List<ItemStack> misc = materialize(pool.getMisc(), random);
        List<ItemStack> blocks = materialize(pool.getBlocks(), random);

        List<ItemStack> generated = new ArrayList<>();
        int count = random.nextInt(4) + 5;

        for (int i = 0; i <= count; i++) {
            if (!armor.isEmpty()) {
                boolean hasFull = opener != null && hasFullArmor(opener);
                if (random.nextInt(hasFull ? 5 : 3) == 1) {
                    List<ItemStack> shuffled = new ArrayList<>(armor);
                    Collections.shuffle(shuffled, random);
                    ItemStack picked = pickBetterArmor(opener, shuffled, generated);
                    if (picked != null) {
                        generated.add(picked);
                    }
                    continue;
                }
            }

            if (!weapons.isEmpty()) {
                ItemStack currentSword = opener == null ? null : findBestSword(opener);
                if (random.nextInt(currentSword == null ? 2 : 5) == 1) {
                    List<ItemStack> shuffled = new ArrayList<>(weapons);
                    Collections.shuffle(shuffled, random);
                    ItemStack picked = pickBetterSword(currentSword, shuffled, generated);
                    if (picked != null) {
                        generated.add(picked);
                        continue;
                    }
                }
            }

            if (!blocks.isEmpty() && !containsBlocks(generated) && random.nextBoolean()) {
                generated.add(blocks.get(random.nextInt(blocks.size())));
                continue;
            }

            if (!misc.isEmpty()) {
                ItemStack candidate = misc.get(random.nextInt(misc.size()));
                if (!generated.contains(candidate)) {
                    generated.add(candidate);
                }
            }
        }
        return generated;
    }

    private static List<ItemStack> materialize(List<LootEntry> entries, Random random) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        List<ItemStack> items = new ArrayList<>(entries.size());
        for (LootEntry entry : entries) {
            items.add(entry.create(random));
        }
        return items;
    }

    private static boolean hasFullArmor(Player player) {
        Inventory inv = player.getInventory();
        return containsType(inv, "HELMET")
                && containsType(inv, "CHESTPLATE")
                && containsType(inv, "LEGGINGS")
                && containsType(inv, "BOOTS");
    }

    private static ItemStack pickBetterSword(ItemStack playerSword, List<ItemStack> candidates, List<ItemStack> chest) {
        for (ItemStack item : candidates) {
            if (containsType(chest, itemCategory(item))) {
                continue;
            }
            if (playerSword == null || isBetter(item, playerSword)) {
                return item;
            }
            return item;
        }
        return null;
    }

    private static ItemStack pickBetterArmor(Player player, List<ItemStack> candidates, List<ItemStack> chest) {
        for (ItemStack item : candidates) {
            String category = itemCategory(item);
            if (containsType(chest, category)) {
                continue;
            }
            if (player == null) {
                return item;
            }
            if (containsType(player.getInventory(), category)) {
                continue;
            }
            ItemStack equipped = equippedPiece(player, category);
            if (equipped != null) {
                if (!hasFullArmor(player)) {
                    continue;
                }
                if (isBetter(item, equipped)) {
                    return item;
                }
                continue;
            }
            return item;
        }
        return null;
    }

    private static ItemStack equippedPiece(Player player, String category) {
        switch (category) {
            case "HELMET":
                return player.getInventory().getHelmet();
            case "CHESTPLATE":
                return player.getInventory().getChestplate();
            case "LEGGINGS":
                return player.getInventory().getLeggings();
            case "BOOTS":
                return player.getInventory().getBoots();
            default:
                return null;
        }
    }

    private static ItemStack findBestSword(Player player) {
        ItemStack best = null;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType().name().contains("SWORD")) {
                if (best == null || isBetter(stack, best)) {
                    best = stack;
                }
            }
        }
        return best;
    }

    private static boolean containsType(Inventory inv, String type) {
        for (ItemStack stack : inv.getContents()) {
            if (stack != null && stack.getType().name().contains(type)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsType(List<ItemStack> items, String type) {
        for (ItemStack stack : items) {
            if (stack != null && stack.getType().name().contains(type)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsBlocks(List<ItemStack> items) {
        for (ItemStack stack : items) {
            if (stack != null && stack.getType().isBlock()) {
                return true;
            }
        }
        return false;
    }

    private static String itemCategory(ItemStack stack) {
        String name = stack.getType().name();
        if (name.contains("HELMET")) return "HELMET";
        if (name.contains("CHESTPLATE")) return "CHESTPLATE";
        if (name.contains("LEGGINGS")) return "LEGGINGS";
        if (name.contains("BOOTS")) return "BOOTS";
        if (name.contains("SWORD")) return "SWORD";
        return name;
    }

    private static int materialTier(ItemStack stack) {
        String name = stack.getType().name();
        if (name.contains("DIAMOND")) return 4;
        if (name.contains("IRON")) return 3;
        if (name.contains("GOLD") || name.contains("LEATHER")) return 2;
        if (name.contains("STONE")) return 1;
        return 0;
    }

    private static boolean isBetter(ItemStack first, ItemStack second) {
        int firstLevels = sumEnchantLevels(first);
        int secondLevels = sumEnchantLevels(second);
        int firstTier = materialTier(first);
        int secondTier = materialTier(second);
        if (firstTier > secondTier) {
            return secondLevels < firstLevels + 1;
        }
        return firstTier == secondTier && firstLevels > secondLevels;
    }

    private static int sumEnchantLevels(ItemStack stack) {
        int sum = 0;
        for (Map.Entry<Enchantment, Integer> entry : stack.getEnchantments().entrySet()) {
            sum += entry.getValue();
        }
        return sum;
    }
}
