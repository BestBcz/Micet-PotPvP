package eu.bcz.micetpvp.emeraldrush;

import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.bcz.micetpvp.mode.shared.BridgeEggHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import eu.revils.revilspvp.kt.util.ItemBuilder;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Shop catalog for Minemen Club-style Emerald Rush (purchased using team Lives,
 * or raw Emeralds when alive on 0 lives).
 */
public enum EmeraldRushShopItem {

    WOOL_64(10, Material.WOOL, 0, 64, "Wool x64", "Wool64", 1, "Team-colored building blocks."),
    PLANKS_16(11, Material.WOOD, 0, 16, "Oak Planks x16", "Planks16", 1, "Durable wooden defence blocks."),
    END_STONE_12(12, Material.ENDER_STONE, 0, 12, "End Stone x12", "EndStone12", 1, "Blast-resistant defence blocks."),
    FIREBALL(13, Material.FIREBALL, 0, 1, "Fireball", "Fireball", 1, "Right-click to launch a fireball."),
    TNT(14, Material.TNT, 0, 1, "TNT", "Tnt", 1, "Auto-primes on placement."),
    BRIDGE_EGG(15, Material.EGG, 0, 1, "Bridge Egg", "BridgeEgg", 2, "Creates a wool bridge along its flight path."),
    ENDER_PEARL(16, Material.ENDER_PEARL, 0, 1, "Ender Pearl", "EnderPearl", 3, "Teleport across islands."),

    IRON_SWORD(19, Material.IRON_SWORD, 0, 1, "Iron Sword", "IronSword", 1, "Upgraded melee sword (lost on death)."),
    DIAMOND_SWORD(20, Material.DIAMOND_SWORD, 0, 1, "Diamond Sword", "DiamondSword", 2, "High-damage diamond sword (lost on death)."),
    DIAMOND_PICKAXE(21, Material.DIAMOND_PICKAXE, 0, 1, "Diamond Pickaxe", "DiamondPickaxe", 2, "Efficiency II pickaxe (lost on death)."),
    BOW_AND_ARROWS(22, Material.BOW, 0, 1, "Bow & 8 Arrows", "BowAndArrows", 2, "Ranged bow with 8 arrows."),
    GOLDEN_APPLE(23, Material.GOLDEN_APPLE, 0, 1, "Golden Apple", "GoldenApple", 1, "Restores health and absorption."),
    SNOWBALLS_8(24, Material.SNOW_BALL, 0, 8, "Snowballs x8", "Snowballs8", 1, "Knock opponents off bridges."),
    SPEED_POTION(25, Material.POTION, 8194, 1, "Speed II Potion (0:45)", "SpeedPotion", 1, "45 seconds of Speed II."),

    JUMP_POTION(30, Material.POTION, 8203, 1, "Jump V Potion (0:45)", "JumpPotion", 1, "45 seconds of Jump Boost V."),
    IRON_ARMOR(31, Material.IRON_BOOTS, 0, 1, "Permanent Iron Armor", "IronArmor", 3, "Permanent Iron Leggings & Boots until match end."),
    DIAMOND_ARMOR(32, Material.DIAMOND_BOOTS, 0, 1, "Permanent Diamond Armor", "DiamondArmor", 6, "Permanent Diamond Leggings & Boots until match end.");

    private final int slot;
    private final Material iconMaterial;
    private final short iconData;
    private final int iconAmount;
    private final String displayName;
    private final String configKey;
    private final int defaultCost;
    private final String description;

    EmeraldRushShopItem(int slot, Material iconMaterial, int iconData, int iconAmount,
                        String displayName, String configKey, int defaultCost, String description) {
        this.slot = slot;
        this.iconMaterial = iconMaterial;
        this.iconData = (short) iconData;
        this.iconAmount = iconAmount;
        this.displayName = displayName;
        this.configKey = configKey;
        this.defaultCost = defaultCost;
        this.description = description;
    }

    public int getSlot() {
        return slot;
    }

    public Material getIconMaterial() {
        return iconMaterial;
    }

    public short getIconData() {
        return iconData;
    }

    public int getIconAmount() {
        return iconAmount;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public int getCost() {
        return ModeConfig.emeraldRushShopCost(configKey, defaultCost);
    }

    public EmeraldRushMatchData.ArmorTier getArmorUpgradeTier() {
        if (this == IRON_ARMOR) {
            return EmeraldRushMatchData.ArmorTier.IRON;
        }
        if (this == DIAMOND_ARMOR) {
            return EmeraldRushMatchData.ArmorTier.DIAMOND;
        }
        return null;
    }

    public void grantTo(Match match, EmeraldRushMatchData data, Player player) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        switch (this) {
            case WOOL_64: {
                byte woolData = team == null ? 0 : TeamKitColorUtils.getTeamDyeColor(match, team).getWoolData();
                player.getInventory().addItem(new ItemStack(Material.WOOL, 64, woolData));
                break;
            }
            case PLANKS_16:
                player.getInventory().addItem(new ItemStack(Material.WOOD, 16));
                break;
            case END_STONE_12:
                player.getInventory().addItem(new ItemStack(Material.ENDER_STONE, 12));
                break;
            case FIREBALL:
                player.getInventory().addItem(ItemBuilder.of(Material.FIREBALL, 1)
                        .name(ChatColor.GOLD + "Fireball " + ChatColor.GRAY + "(Right Click)")
                        .build());
                break;
            case TNT:
                player.getInventory().addItem(new ItemStack(Material.TNT, 1));
                break;
            case BRIDGE_EGG:
                player.getInventory().addItem(BridgeEggHelper.createBridgeEgg(1));
                break;
            case ENDER_PEARL:
                player.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 1));
                break;
            case IRON_SWORD:
                replaceOrAddSword(player, new ItemStack(Material.IRON_SWORD, 1));
                break;
            case DIAMOND_SWORD:
                replaceOrAddSword(player, new ItemStack(Material.DIAMOND_SWORD, 1));
                break;
            case DIAMOND_PICKAXE:
                player.getInventory().addItem(ItemBuilder.of(Material.DIAMOND_PICKAXE, 1)
                        .enchant(Enchantment.DIG_SPEED, 2)
                        .enchant(Enchantment.DURABILITY, 3)
                        .build());
                break;
            case BOW_AND_ARROWS:
                player.getInventory().addItem(new ItemStack(Material.BOW, 1));
                player.getInventory().addItem(new ItemStack(Material.ARROW, 8));
                break;
            case GOLDEN_APPLE:
                player.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE, 1));
                break;
            case SNOWBALLS_8:
                player.getInventory().addItem(new ItemStack(Material.SNOW_BALL, 8));
                break;
            case SPEED_POTION: {
                ItemStack potion = new ItemStack(Material.POTION, 1, (short) 8194);
                PotionMeta meta = (PotionMeta) potion.getItemMeta();
                meta.setDisplayName(ChatColor.AQUA + "Speed II Potion (0:45)");
                meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, 900, 1, false), true);
                potion.setItemMeta(meta);
                player.getInventory().addItem(potion);
                break;
            }
            case JUMP_POTION: {
                ItemStack potion = new ItemStack(Material.POTION, 1, (short) 8203);
                PotionMeta meta = (PotionMeta) potion.getItemMeta();
                meta.setDisplayName(ChatColor.GREEN + "Jump V Potion (0:45)");
                meta.addCustomEffect(new PotionEffect(PotionEffectType.JUMP, 900, 4, false), true);
                potion.setItemMeta(meta);
                player.getInventory().addItem(potion);
                break;
            }
            case IRON_ARMOR:
                data.setArmorTier(player, EmeraldRushMatchData.ArmorTier.IRON);
                data.applyArmorTier(player);
                break;
            case DIAMOND_ARMOR:
                data.setArmorTier(player, EmeraldRushMatchData.ArmorTier.DIAMOND);
                data.applyArmorTier(player);
                break;
            default:
                break;
        }
        player.updateInventory();
    }

    private static void replaceOrAddSword(Player player, ItemStack newSword) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item != null && (item.getType() == Material.WOOD_SWORD || item.getType() == Material.STONE_SWORD)) {
                player.getInventory().setItem(i, newSword);
                return;
            }
        }
        player.getInventory().addItem(newSword);
    }
}
