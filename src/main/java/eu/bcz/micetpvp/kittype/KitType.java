package eu.bcz.micetpvp.kittype;

import com.mongodb.client.MongoCollection;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.util.ItemUtils;
import eu.bcz.micetpvp.util.MongoUtils;

import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.craftbukkit.libs.com.google.gson.annotations.SerializedName;
import org.bukkit.inventory.ItemStack;
import org.bukkit.material.MaterialData;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * Denotes a type of Kit, under which players can queue, edit kits,
 * have elo, etc.
 */

// This class purposely uses qLib Gson (as we want to actualy serialize
// the fields within a KitType instead of pretending it's an enum) instead of ours.

public final class KitType {

    private static final String MONGO_COLLECTION_NAME = "kitTypes";
    public static final String BETA_MENU_SUFFIX = " " + ChatColor.GOLD + ChatColor.BOLD + "BETA!!";
    @Getter private static final List<KitType> allTypes = new ArrayList<>();
    public static KitType teamFight = new KitType("team_fight");

    static {
        MongoCollection<Document> collection = MongoUtils.getCollection(MONGO_COLLECTION_NAME);

        collection.find().iterator().forEachRemaining(doc -> {
            allTypes.add(MicetPvP.plainGson.fromJson(doc.toJson(), KitType.class));
        });

        teamFight.icon = new MaterialData(Material.BEACON);
        teamFight.id = "BestBcz";
        teamFight.displayName = "HCF Team Fight";
        teamFight.displayColor = ChatColor.DARK_AQUA;

        allTypes.sort(Comparator.comparing(KitType::getSort));
    }

    public KitType(String id) {
        this.id = id;
    }

    /**
     * Id of this KitType, will be used when serializing the KitType for
     * database storage. Ex: "WIZARD", "NO_ENCHANTS", "SOUP"
     */
    @Getter @SerializedName("_id") private String id;

    /**
     * Display name of this KitType, will be used when communicating a KitType
     * to playerrs. Ex: "Wizard", "No Enchants", "Soup"
     */
    @Setter private String displayName;

    /**
     * Display color for this KitType, will be used in messages
     * or scoreboards sent to players.
     */
    @Getter @Setter private ChatColor displayColor;

    /**
     * Material info which will be used when rendering this
     * kit in selection menus and such.
     */
    @Setter private MaterialData icon;

    /**
     * Items which will be available for players to grab in the kit
     * editor, when making kits for this kit type.
     */
    private ItemStack[] editorItems = new ItemStack[0];

    /**
     * The armor that will be applied to players for this kit type.
     * Currently players are not allowed to edit their armor, they are
     * always given this armor.
     */
    private ItemStack[] defaultArmor = new ItemStack[0];

    /**
     * The default inventory that will be applied to players for this kit type.
     * Players are always allowed to rearange this inventory, so this only serves
     * as a default (in contrast to defaultArmor)
     */
    private ItemStack[] defaultInventory = new ItemStack[0];

    /**
     * Potion effects applied to players when this kit type is loaded.
     */
    @Getter @Setter private List<PotionEffect> defaultPotionEffects = new ArrayList<>();

    /**
     * Determines if players are allowed to spawn in items while editing their kits.
     * For some kit types (ex archer and axe) players can only rearange items in kits,
     * whereas some kit types (ex HCTeams and soup) allow spawning in items as well.
     */
    @Getter @Setter private boolean editorSpawnAllowed = true;

    /**
     * Determines if normal, non-admin players should be able to see this KitType.
     */
    @Getter @Setter private boolean hidden = false;

    /**
     * Determines if this kit type should display a gold bold BETA badge in menus
     * without changing its raw displayName used in short tags such as queue nametags.
     */
    @Getter @Setter private boolean beta = false;

    /**
     * Determines how players regain health in matches using this KitType.
     * This is used primarily for applying logic for souping + rendering
     * heals remaining in the post match inventory
     */
    @Getter @Setter private HealingMethod healingMethod = HealingMethod.POTIONS;

    /**
     * Determines if players are allowed to build in matches using this KitType.
     */
    @Getter @Setter private boolean buildingAllowed = false;

    /**
     * Determines if health is shown below the player's name-tags in matches using this KitType.
     */
    @Getter @Setter private boolean healthShown = false;

    /**
     * Determines if natural health regeneration should happen in matches using this KitType.
     */
    @Getter @Setter private boolean hardcoreHealing = false;

    /**
     * Determines if players playing a match using this KitType should take damage when their ender pearl lands.
     */
    @Getter @Setter private boolean pearlDamage = true;

    /**
     * Determines if players should consume hunger while in matches using this KitType.
     */
    @Getter @Setter private boolean noHunger = false;

    /**
     * Determines the order used when displaying lists of KitTypes to players.
     * (Lowest to highest)
     */
    @Getter @Setter private int sort = 0;

    @Getter @Setter private boolean supportsRanked = false;

    /**
     * Determines if this kit type can be used in bot duels.
     */
    @Getter @Setter private boolean botDuelEnabled = false;

    /**
     * Determines the knockback profile the kit will use for matches.
     */
    @Getter @Setter private String knockbackProfile;

    public static KitType byId(String id) {
        for (KitType kitType : allTypes) {
            if (kitType.getId().equalsIgnoreCase(id)) {
                return kitType;
            }
        }

        return null;
    }

    /**
     * BedFight is a gameplay mode backed by a normal KitType. Accepting the
     * common separators keeps existing databases flexible while still making
     * the mode opt-in by name.
     */
    private String normalizedId() {
        return id == null ? "" : id.replace("_", "").replace("-", "");
    }

    public boolean isBedFight() {
        return normalizedId().equalsIgnoreCase("BedFight");
    }

    public boolean isTopFight() {
        return normalizedId().equalsIgnoreCase("TopFight");
    }

    public boolean isFireballFight() {
        String normalized = normalizedId();
        return normalized.equalsIgnoreCase("FireballFight") || normalized.equalsIgnoreCase("FBF");
    }

    public boolean isBlockFight() {
        String normalized = normalizedId();
        return normalized.equalsIgnoreCase("Placement")
                || normalized.equalsIgnoreCase("BlockPlacement")
                || normalized.equalsIgnoreCase("BlockFight");
    }

    public boolean isEmeraldRush() {
        return normalizedId().equalsIgnoreCase("EmeraldRush");
    }

    public boolean isSkyWars() {
        return normalizedId().equalsIgnoreCase("SkyWars");
    }

    public boolean isFinalUhc() {
        return normalizedId().equalsIgnoreCase("FinalUHC");
    }

    public String getColoredDisplayName() {
        return displayColor + displayName;
    }

    public String getMenuDisplayName() {
        String base = displayName == null ? "" : ChatColor.translateAlternateColorCodes('&', displayName);
        return beta ? base + BETA_MENU_SUFFIX : base;
    }

    public String getPlainMenuDisplayName() {
        String base = displayName == null ? "" : ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', displayName));
        return beta ? base + BETA_MENU_SUFFIX : base;
    }

    public String formatMenuTitle(String prefix, String suffix) {
        String safePrefix = prefix == null ? "" : prefix;
        String safeSuffix = suffix == null ? "" : suffix;
        String base = displayName == null ? "" : ChatColor.translateAlternateColorCodes('&', displayName);
        if (beta) {
            String reset = safeSuffix.isEmpty() ? "" : ChatColor.RESET.toString();
            String withBeta = safePrefix + base + BETA_MENU_SUFFIX + reset + safeSuffix;
            if (withBeta.length() <= 32) {
                return withBeta;
            }
        }
        String fallback = safePrefix + base + safeSuffix;
        if (fallback.length() <= 32) {
            return fallback;
        }
        int cut = 32;
        if (fallback.charAt(cut - 1) == ChatColor.COLOR_CHAR) {
            cut--;
        }
        return fallback.substring(0, cut);
    }

    public void saveAsync() {
        // Never persist the menu API's decorative filler as an editor item.
        editorItems = ItemUtils.removeMenuPlaceholders(editorItems);

        Bukkit.getScheduler().runTaskAsynchronously(MicetPvP.getInstance(), () -> {
            MongoCollection<Document> collection = MongoUtils.getCollection(MONGO_COLLECTION_NAME);
            Document kitTypeDoc = Document.parse(MicetPvP.plainGson.toJson(this));
            kitTypeDoc.remove("_id"); // upserts with an _id field is weird.

            Document query = new Document("_id", id);
            Document kitUpdate = new Document("$set", kitTypeDoc);

            collection.updateOne(query, kitUpdate, MongoUtils.UPSERT_OPTIONS);
        });
    }

    public void deleteAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(MicetPvP.getInstance(), () -> {
            MongoCollection<Document> collection = MongoUtils.getCollection(MONGO_COLLECTION_NAME);
            collection.deleteOne(new Document("_id", id));
        });
    }

    @Override
    public String toString() {
        return displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public MaterialData getIcon() {
        return icon;
    }

    public ItemStack[] getEditorItems() {
        return ItemUtils.removeMenuPlaceholders(editorItems);
    }

    public void setEditorItems(ItemStack[] editorItems) {
        this.editorItems = ItemUtils.removeMenuPlaceholders(editorItems);
    }

    public void setDefaultArmor(ItemStack[] defaultArmor) {
        this.defaultArmor = ItemUtils.cloneItems(defaultArmor);
    }

    public void setDefaultInventory(ItemStack[] defaultInventory) {
        this.defaultInventory = ItemUtils.cloneItems(defaultInventory);
    }

    public ItemStack[] getDefaultArmor() {
        return ItemUtils.cloneItems(defaultArmor);
    }

    public ItemStack[] getDefaultInventory() {
        return ItemUtils.cloneItems(defaultInventory);
    }

}
