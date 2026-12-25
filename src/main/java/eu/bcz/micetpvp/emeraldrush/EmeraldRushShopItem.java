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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Minemen Club-synced 6-row Item Shop catalog for Emerald Rush.
 */
public enum EmeraldRushShopItem {

    // Row 1 (Combat & Explosives)
    GOLDEN_APPLE(10, Material.GOLDEN_APPLE, 0, 1, "Golden Apple", "GoldenApple", 1, "Restores health and absorption."),
    FIREBALL(11, Material.FIREBALL, 0, 1, "Fireball", "Fireball", 2, "Right-click to shoot a fireball."),
    TNT(12, Material.TNT, 0, 1, "TNT", "Tnt", 1, "Auto-primes on placement."),
    SNOWBALLS_3(13, Material.SNOW_BALL, 0, 3, "Snowball", "Snowballs3", 2, "3x Snowballs to knock enemies off bridges."),
    ENDER_PEARL(14, Material.ENDER_PEARL, 0, 1, "Ender Pearl", "EnderPearl", 4, "Teleport across islands."),

    // Row 2 (Gear & Utility)
    DIAMOND_PICKAXE(19, Material.DIAMOND_PICKAXE, 0, 1, "Diamond Pickaxe", "DiamondPickaxe", 4, "Efficiency II pickaxe (lost on death)."),
    DIAMOND_SWORD(20, Material.DIAMOND_SWORD, 0, 1, "Diamond Sword", "DiamondSword", 2, "Upgraded melee sword (lost on death)."),
    DIAMOND_ARMOR(21, Material.DIAMOND_CHESTPLATE, 0, 1, "Diamond Armor", "DiamondArmor", 6, "Permanent Diamond Leggings & Boots until match end."),
    KNOCKBACK_STICK(22, Material.STICK, 0, 1, "Stick (Knockback II)", "KnockbackStick", 2, "Knockback II stick for void knockoffs."),
    BRIDGE_EGG(23, Material.EGG, 0, 1, "Bridge Egg", "BridgeEgg", 2, "Creates a wool bridge along its flight path."),

    // Row 3 (Ranged)
    BOW_POWER(28, Material.BOW, 0, 1, "Bow (Power I)", "BowPower", 4, "Power I bow (lost on death)."),
    ARROWS_8(29, Material.ARROW, 0, 8, "Arrow", "Arrows8", 1, "8x Arrows."),

    // Row 4 (Potions)
    SPEED_POTION(37, Material.POTION, 8194, 1, "Speed II Potion (45s)", "SpeedPotion", 2, "45 seconds of Speed II."),
    JUMP_POTION(38, Material.POTION, 8203, 1, "Jump V Potion (45s)", "JumpPotion", 2, "45 seconds of Jump Boost V."),
    DAMAGE_POTION(39, Material.POTION, 16460, 1, "Damage Potion", "DamagePotion", 3, "Splash Instant Damage I."),
    INVISIBILITY_POTION(40, Material.POTION, 8206, 1, "Invisibility Potion (30s)", "InvisibilityPotion", 3, "30 seconds of Invisibility."),

    // Row 5 (Blocks)
    WOOL_64(46, Material.WOOL, 0, 64, "Wool", "Wool64", 1, "64x Team-colored wool blocks."),
    OAK_WOOD_16(47, Material.WOOD, 0, 16, "Oak Wood", "OakWood16", 2, "16x Oak Wood Planks."),
    OBSIDIAN(48, Material.OBSIDIAN, 0, 1, "Obsidian", "Obsidian", 3, "Blast-resistant defence block.");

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

    public int getUnlockDelaySeconds() {
        if (this == ENDER_PEARL) {
            return ModeConfig.emeraldRushEnderPearlUnlockSeconds();
        }
        if (this == DAMAGE_POTION) {
            return ModeConfig.emeraldRushDamagePotionUnlockSeconds();
        }
        if (this == INVISIBILITY_POTION) {
            return ModeConfig.emeraldRushInvisibilityUnlockSeconds();
        }
        return 0;
    }

    public EmeraldRushMatchData.ArmorTier getArmorUpgradeTier() {
        if (this == DIAMOND_ARMOR) {
            return EmeraldRushMatchData.ArmorTier.DIAMOND;
        }
        return null;
    }

    public void grantTo(Match match, EmeraldRushMatchData data, Player player) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        switch (this) {
            case GOLDEN_APPLE:
                player.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE, 1));
                break;
            case FIREBALL:
                player.getInventory().addItem(ItemBuilder.of(Material.FIREBALL, 1)
                        .name(ChatColor.AQUA + "Fireball " + ChatColor.GRAY + "(Right Click)")
                        .addToLore(ChatColor.GRAY + "Right-click to shoot!")
                        .build());
                break;
            case TNT:
                player.getInventory().addItem(new ItemStack(Material.TNT, 1));
                break;
            case SNOWBALLS_3:
                player.getInventory().addItem(new ItemStack(Material.SNOW_BALL, 3));
                break;
            case ENDER_PEARL:
                player.getInventory().addItem(new ItemStack(Material.ENDER_PEARL, 1));
                break;
            case DIAMOND_PICKAXE: {
                ItemStack pick = ItemBuilder.of(Material.DIAMOND_PICKAXE, 1)
                        .enchant(Enchantment.DIG_SPEED, 2)
                        .build();
                makeUnbreakable(pick);
                player.getInventory().addItem(pick);
                break;
            }
            case DIAMOND_SWORD: {
                ItemStack sword = new ItemStack(Material.DIAMOND_SWORD, 1);
                makeUnbreakable(sword);
                replaceOrAddSword(player, sword);
                break;
            }
            case DIAMOND_ARMOR:
                data.setArmorTier(player, EmeraldRushMatchData.ArmorTier.DIAMOND);
                data.applyArmorTier(player);
                break;
            case KNOCKBACK_STICK:
                player.getInventory().addItem(ItemBuilder.of(Material.STICK, 1)
                        .name(ChatColor.AQUA + "Stick " + ChatColor.GRAY + "(Knockback II)")
                        .enchant(Enchantment.KNOCKBACK, 2)
                        .build());
                break;
            case BRIDGE_EGG:
                player.getInventory().addItem(BridgeEggHelper.createBridgeEgg(1));
                break;
            case BOW_POWER: {
                ItemStack bow = ItemBuilder.of(Material.BOW, 1)
                        .enchant(Enchantment.ARROW_DAMAGE, 1)
                        .build();
                makeUnbreakable(bow);
                player.getInventory().addItem(bow);
                break;
            }
            case ARROWS_8:
                player.getInventory().addItem(new ItemStack(Material.ARROW, 8));
                break;
            case SPEED_POTION: {
                ItemStack potion = new ItemStack(Material.POTION, 1, (short) 8194);
                PotionMeta meta = (PotionMeta) potion.getItemMeta();
                meta.setDisplayName(ChatColor.AQUA + "Speed II Potion (45s)");
                meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, 900, 1, false), true);
                potion.setItemMeta(meta);
                player.getInventory().addItem(potion);
                break;
            }
            case JUMP_POTION: {
                ItemStack potion = new ItemStack(Material.POTION, 1, (short) 8203);
                PotionMeta meta = (PotionMeta) potion.getItemMeta();
                meta.setDisplayName(ChatColor.GREEN + "Jump V Potion (45s)");
                meta.addCustomEffect(new PotionEffect(PotionEffectType.JUMP, 900, 4, false), true);
                potion.setItemMeta(meta);
                player.getInventory().addItem(potion);
                break;
            }
            case DAMAGE_POTION: {
                ItemStack potion = new ItemStack(Material.POTION, 1, (short) 16460);
                PotionMeta meta = (PotionMeta) potion.getItemMeta();
                meta.setDisplayName(ChatColor.RED + "Damage Potion");
                potion.setItemMeta(meta);
                player.getInventory().addItem(potion);
                break;
            }
            case INVISIBILITY_POTION: {
                ItemStack potion = new ItemStack(Material.POTION, 1, (short) 8206);
                PotionMeta meta = (PotionMeta) potion.getItemMeta();
                meta.setDisplayName(ChatColor.GRAY + "Invisibility Potion (30s)");
                meta.addCustomEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 600, 0, false), true);
                potion.setItemMeta(meta);
                player.getInventory().addItem(potion);
                break;
            }
            case WOOL_64: {
                byte woolData = team == null ? 0 : TeamKitColorUtils.getTeamDyeColor(match, team).getWoolData();
                player.getInventory().addItem(new ItemStack(Material.WOOL, 64, woolData));
                break;
            }
            case OAK_WOOD_16:
                player.getInventory().addItem(new ItemStack(Material.WOOD, 16));
                break;
            case OBSIDIAN:
                player.getInventory().addItem(new ItemStack(Material.OBSIDIAN, 1));
                break;
            default:
                break;
        }
        player.updateInventory();
    }

    private static void makeUnbreakable(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.spigot().setUnbreakable(true);
            item.setItemMeta(meta);
        }
    }

    private static void replaceOrAddSword(Player player, ItemStack newSword) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item != null && (item.getType() == Material.WOOD_SWORD
                    || item.getType() == Material.STONE_SWORD
                    || item.getType() == Material.IRON_SWORD)) {
                player.getInventory().setItem(i, newSword);
                return;
            }
        }
        player.getInventory().addItem(newSword);
    }
}
