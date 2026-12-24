package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.logging.Logger;

/**
 * Loads and reloads standalone plugins/MicetPvP/events.yml (kept separate from config.yml).
 */
public final class EventConfig {

    public static final String FILE_NAME = "events.yml";

    private final JavaPlugin plugin;
    private final File file;
    private final Logger logger;

    private YamlConfiguration yaml;

    private int publicJoinCountdownSeconds = 45;
    private int publicBroadcastIntervalSeconds = 15;
    private int publicMaxQueueSize = 10;
    private int publicHostCooldownSeconds = 300;
    private final Map<EventType, Integer> maxInstances = new EnumMap<>(EventType.class);

    private int partyDuoPairingSeconds = 10;

    private int tournamentRoundCountdownSeconds = 30;
    private int tournamentBroadcastIntervalSeconds = 60;
    private int tournamentArenaWaitTimeoutSeconds = 180;
    private List<Integer> tournamentRequiredTeamOptions = Arrays.asList(4, 8, 16, 32);
    private List<Integer> tournamentTeamSizeOptions = Arrays.asList(1, 2, 3, 4);

    private List<String> bracketsKitIds = Arrays.asList("NODEBUFF", "SOUP", "AxePvP", "CLASSIC");
    private List<String> lmsKitIds = Arrays.asList("NODEBUFF", "SOUP", "AxePvP", "CLASSIC");

    private double skywarsBuffedDistance = 15.0D;
    private double skywarsGodlyDistance = 30.0D;
    private final Map<String, SkywarsTypeConfig> skywarsTypes = new LinkedHashMap<>();

    private boolean npcEnabled = true;
    private String npcName = "&b&lTournament";
    private Material npcHeldItem = Material.DIAMOND_SWORD;
    private double npcHologramHeightOffset = 2.85D;
    private String npcSkinTexture = "";
    private String npcSkinSignature = "";
    private Location npcLocation;

    public EventConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = plugin != null && plugin.getDataFolder() != null
                ? new File(plugin.getDataFolder(), FILE_NAME)
                : null;
        this.logger = plugin != null ? plugin.getLogger() : Logger.getLogger(EventConfig.class.getName());
        reload();
    }

    /** Test-friendly constructor loading directly from an explicit YamlConfiguration. */
    public EventConfig(YamlConfiguration yaml) {
        this.plugin = null;
        this.file = null;
        this.logger = Logger.getLogger(EventConfig.class.getName());
        this.yaml = yaml == null ? new YamlConfiguration() : yaml;
        parse();
    }

    public static EventConfig loadBundledDefault() {
        YamlConfiguration bundled = loadBundledYaml();
        return new EventConfig(bundled);
    }

    public void reload() {
        if (plugin != null && file != null) {
            if (!file.exists()) {
                try {
                    plugin.saveResource(FILE_NAME, false);
                } catch (IllegalArgumentException ignored) {
                    // Resource absent in test environment; fall back to bundled stream.
                }
            }
        }
        if (file != null && file.exists()) {
            yaml = YamlConfiguration.loadConfiguration(file);
            YamlConfiguration defaults = loadBundledYaml();
            if (defaults != null) {
                yaml.setDefaults(defaults);
            }
        } else {
            yaml = loadBundledYaml();
            if (yaml == null) {
                yaml = new YamlConfiguration();
            }
        }
        parse();
    }

    private static YamlConfiguration loadBundledYaml() {
        InputStream stream = EventConfig.class.getResourceAsStream("/" + FILE_NAME);
        if (stream == null) {
            return new YamlConfiguration();
        }
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            YamlConfiguration cfg = new YamlConfiguration();
            cfg.load(reader);
            return cfg;
        } catch (Exception ex) {
            return new YamlConfiguration();
        }
    }

    private void parse() {
        publicJoinCountdownSeconds = Math.max(5, yaml.getInt("Public.JoinCountdownSeconds", 45));
        publicBroadcastIntervalSeconds = Math.max(5, yaml.getInt("Public.BroadcastIntervalSeconds", 15));
        publicMaxQueueSize = Math.max(1, yaml.getInt("Public.MaxQueueSize", 10));
        publicHostCooldownSeconds = Math.max(0, yaml.getInt("Public.HostCooldownSeconds", 300));

        maxInstances.clear();
        maxInstances.put(EventType.SUMO, Math.max(1, yaml.getInt("Public.MaxInstances.Sumo", 1)));
        maxInstances.put(EventType.BRACKETS, Math.max(1, yaml.getInt("Public.MaxInstances.Brackets", 1)));
        maxInstances.put(EventType.LMS, Math.max(1, yaml.getInt("Public.MaxInstances.LMS", 5)));
        maxInstances.put(EventType.SKYWARS, Math.max(1, yaml.getInt("Public.MaxInstances.Skywars", 2)));
        maxInstances.put(EventType.TOURNAMENT, Math.max(1, yaml.getInt("Public.MaxInstances.Tournament", 1)));

        partyDuoPairingSeconds = Math.max(0, yaml.getInt("Party.DuoPairingSeconds", 10));

        tournamentRoundCountdownSeconds = Math.max(5, yaml.getInt("Tournament.RoundCountdownSeconds", 30));
        tournamentBroadcastIntervalSeconds = Math.max(10, yaml.getInt("Tournament.BroadcastIntervalSeconds", 60));
        tournamentArenaWaitTimeoutSeconds = Math.max(15, yaml.getInt("Tournament.ArenaWaitTimeoutSeconds", 180));

        List<Integer> reqOptions = parsePositiveInts(yaml.getIntegerList("Tournament.RequiredTeamOptions"), 2);
        tournamentRequiredTeamOptions = reqOptions.isEmpty() ? Arrays.asList(4, 8, 16, 32) : reqOptions;

        List<Integer> sizeOptions = parsePositiveInts(yaml.getIntegerList("Tournament.TeamSizeOptions"), 1);
        tournamentTeamSizeOptions = sizeOptions.isEmpty() ? Arrays.asList(1, 2, 3, 4) : sizeOptions;

        List<String> bKits = yaml.getStringList("Brackets.Kits");
        bracketsKitIds = bKits != null && !bKits.isEmpty()
                ? Collections.unmodifiableList(new ArrayList<>(bKits))
                : Arrays.asList("NODEBUFF", "SOUP", "AxePvP", "CLASSIC");

        List<String> lKits = yaml.getStringList("LMS.Kits");
        lmsKitIds = lKits != null && !lKits.isEmpty()
                ? Collections.unmodifiableList(new ArrayList<>(lKits))
                : Arrays.asList("NODEBUFF", "SOUP", "AxePvP", "CLASSIC");

        skywarsBuffedDistance = Math.max(1.0D, yaml.getDouble("Skywars.LootTiers.BuffedDistance", 15.0D));
        skywarsGodlyDistance = Math.max(skywarsBuffedDistance, yaml.getDouble("Skywars.LootTiers.GodlyDistance", 30.0D));
        parseSkywarsTypes();

        npcEnabled = yaml.getBoolean("Npc.Enabled", true);
        npcName = yaml.getString("Npc.Name", "&b&lTournament");
        npcHeldItem = parseMaterial(yaml.getString("Npc.HeldItem", "DIAMOND_SWORD"), Material.DIAMOND_SWORD);
        npcHologramHeightOffset = yaml.getDouble("Npc.HologramHeightOffset", 2.85D);
        npcSkinTexture = yaml.getString("Npc.Skin.Texture", "");
        npcSkinSignature = yaml.getString("Npc.Skin.Signature", "");
        npcLocation = readLocation(yaml.getConfigurationSection("Npc.Location"));
    }

    private void parseSkywarsTypes() {
        skywarsTypes.clear();
        ConfigurationSection typesSection = yaml.getConfigurationSection("Skywars.Types");
        if (typesSection == null) {
            return;
        }
        for (String key : typesSection.getKeys(false)) {
            ConfigurationSection section = typesSection.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            ItemStack icon = parseIcon(section.getString("Icon", "STONE_SWORD"));
            Map<LootTier, LootTierPool> tiers = new EnumMap<>(LootTier.class);
            for (LootTier tier : LootTier.values()) {
                ConfigurationSection tierSec = section.getConfigurationSection(tier.configKey);
                tiers.put(tier, parseTierPool(tierSec));
            }
            skywarsTypes.put(key, new SkywarsTypeConfig(key, icon, tiers));
        }
    }

    private LootTierPool parseTierPool(ConfigurationSection sec) {
        if (sec == null) {
            return LootTierPool.EMPTY;
        }
        return new LootTierPool(
                parseLootEntries(sec.getStringList("Weapons")),
                parseLootEntries(sec.getStringList("Armor")),
                parseLootEntries(sec.getStringList("Misc")),
                parseLootEntries(sec.getStringList("Blocks"))
        );
    }

    private List<LootEntry> parseLootEntries(List<String> specs) {
        if (specs == null || specs.isEmpty()) {
            return Collections.emptyList();
        }
        List<LootEntry> result = new ArrayList<>();
        for (String spec : specs) {
            LootEntry parsed = parseLootEntry(spec);
            if (parsed != null) {
                result.add(parsed);
            }
        }
        return Collections.unmodifiableList(result);
    }

    LootEntry parseLootEntry(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] tokens = raw.trim().split("\\s+");
        String[] matParts = tokens[0].split(":", 2);
        Material material = Material.matchMaterial(matParts[0]);
        if (material == null) {
            logger.warning("events.yml: unknown material '" + tokens[0] + "' in Skywars loot entry.");
            return null;
        }
        short data = 0;
        if (matParts.length == 2) {
            try {
                data = Short.parseShort(matParts[1]);
            } catch (NumberFormatException ignored) {
                logger.warning("events.yml: invalid durability '" + matParts[1] + "' for " + tokens[0]);
            }
        }

        int minAmount = 1;
        int maxAmount = 1;
        Map<Enchantment, Integer> enchants = new LinkedHashMap<>();

        for (int i = 1; i < tokens.length; i++) {
            String token = tokens[i];
            if (token.contains(":")) {
                String[] enchParts = token.split(":", 2);
                Enchantment enchantment = resolveEnchantment(enchParts[0].toUpperCase(Locale.ROOT));
                if (enchantment == null) {
                    logger.warning("events.yml: unknown enchantment '" + enchParts[0] + "' in Skywars loot.");
                    continue;
                }
                try {
                    int level = Integer.parseInt(enchParts[1]);
                    if (level > 0) {
                        enchants.put(enchantment, level);
                    }
                } catch (NumberFormatException ignored) {
                    logger.warning("events.yml: invalid enchant level '" + enchParts[1] + "'.");
                }
            } else {
                String[] range = token.split("-", 2);
                try {
                    minAmount = Math.max(1, Integer.parseInt(range[0]));
                    maxAmount = range.length == 2 ? Math.max(minAmount, Integer.parseInt(range[1])) : minAmount;
                } catch (NumberFormatException ignored) {
                    logger.warning("events.yml: invalid amount '" + token + "' in Skywars loot.");
                }
            }
        }
        return new LootEntry(material, data, minAmount, maxAmount, enchants);
    }

    private ItemStack parseIcon(String spec) {
        LootEntry entry = parseLootEntry(spec);
        if (entry == null) {
            return new ItemStack(Material.STONE_SWORD);
        }
        return entry.create(new Random(0L));
    }

    private Material parseMaterial(String name, Material fallback) {
        Material mat = name == null ? null : Material.matchMaterial(name.trim());
        return mat != null ? mat : fallback;
    }

    private static Enchantment resolveEnchantment(String upperName) {
        Enchantment byName = Enchantment.getByName(upperName);
        if (byName != null) {
            return byName;
        }
        try {
            Object val = Enchantment.class.getField(upperName).get(null);
            if (val instanceof Enchantment) {
                return (Enchantment) val;
            }
        } catch (ReflectiveOperationException ignored) {
        }
        return null;
    }

    private List<Integer> parsePositiveInts(List<Integer> values, int min) {
        if (values == null) {
            return Collections.emptyList();
        }
        List<Integer> out = new ArrayList<>();
        for (Integer value : values) {
            if (value != null && value >= min && !out.contains(value)) {
                out.add(value);
            }
        }
        return Collections.unmodifiableList(out);
    }

    private Location readLocation(ConfigurationSection sec) {
        if (sec == null) {
            return null;
        }
        String worldName = sec.getString("World");
        if (worldName == null || worldName.trim().isEmpty()) {
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        return new Location(
                world,
                sec.getDouble("X"),
                sec.getDouble("Y"),
                sec.getDouble("Z"),
                (float) sec.getDouble("Yaw"),
                (float) sec.getDouble("Pitch")
        );
    }

    public void saveNpcLocation(Location location) throws IOException {
        this.npcLocation = location == null ? null : location.clone();
        if (yaml == null) {
            yaml = new YamlConfiguration();
        }
        if (location == null || location.getWorld() == null) {
            yaml.set("Npc.Location", null);
        } else {
            yaml.set("Npc.Location.World", location.getWorld().getName());
            yaml.set("Npc.Location.X", location.getX());
            yaml.set("Npc.Location.Y", location.getY());
            yaml.set("Npc.Location.Z", location.getZ());
            yaml.set("Npc.Location.Yaw", location.getYaw());
            yaml.set("Npc.Location.Pitch", location.getPitch());
        }
        if (file != null) {
            if (file.getParentFile() != null && !file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            yaml.save(file);
        }
    }

    public List<KitType> resolveValidKits(EventType type) {
        List<String> configured = type == EventType.LMS ? lmsKitIds : bracketsKitIds;
        List<KitType> valid = new ArrayList<>();
        for (String id : configured) {
            KitType kit = KitType.byId(id);
            if (kit != null) {
                valid.add(kit);
            } else {
                logger.fine("events.yml: skipping missing KitType '" + id + "' for " + type.getId());
            }
        }
        return valid;
    }

    public int getPublicJoinCountdownSeconds() {
        return publicJoinCountdownSeconds;
    }

    public int getPublicBroadcastIntervalSeconds() {
        return publicBroadcastIntervalSeconds;
    }

    public int getPublicMaxQueueSize() {
        return publicMaxQueueSize;
    }

    public int getPublicHostCooldownSeconds() {
        return publicHostCooldownSeconds;
    }

    public int getMaxInstances(EventType type) {
        return maxInstances.getOrDefault(type, 1);
    }

    public int getPartyDuoPairingSeconds() {
        return partyDuoPairingSeconds;
    }

    public int getTournamentRoundCountdownSeconds() {
        return tournamentRoundCountdownSeconds;
    }

    public int getTournamentBroadcastIntervalSeconds() {
        return tournamentBroadcastIntervalSeconds;
    }

    public int getTournamentArenaWaitTimeoutSeconds() {
        return tournamentArenaWaitTimeoutSeconds;
    }

    public List<Integer> getTournamentRequiredTeamOptions() {
        return tournamentRequiredTeamOptions;
    }

    public List<Integer> getTournamentTeamSizeOptions() {
        return tournamentTeamSizeOptions;
    }

    public List<String> getBracketsKitIds() {
        return bracketsKitIds;
    }

    public List<String> getLmsKitIds() {
        return lmsKitIds;
    }

    public double getSkywarsBuffedDistance() {
        return skywarsBuffedDistance;
    }

    public double getSkywarsGodlyDistance() {
        return skywarsGodlyDistance;
    }

    public Map<String, SkywarsTypeConfig> getSkywarsTypes() {
        return Collections.unmodifiableMap(skywarsTypes);
    }

    public SkywarsTypeConfig getSkywarsType(String name) {
        if (name != null) {
            for (Map.Entry<String, SkywarsTypeConfig> entry : skywarsTypes.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(name)) {
                    return entry.getValue();
                }
            }
        }
        return skywarsTypes.isEmpty() ? null : skywarsTypes.values().iterator().next();
    }

    public boolean isNpcEnabled() {
        return npcEnabled;
    }

    public String getNpcName() {
        return ChatColor.translateAlternateColorCodes('&', npcName == null ? "&b&lTournament" : npcName);
    }

    public Material getNpcHeldItem() {
        return npcHeldItem;
    }

    public double getNpcHologramHeightOffset() {
        return npcHologramHeightOffset;
    }

    public String getNpcSkinTexture() {
        return npcSkinTexture == null ? "" : npcSkinTexture;
    }

    public String getNpcSkinSignature() {
        return npcSkinSignature == null ? "" : npcSkinSignature;
    }

    public Location getNpcLocation() {
        return npcLocation == null ? null : npcLocation.clone();
    }

    public enum LootTier {
        NORMAL("Normal"),
        BUFFED("Buffed"),
        GODLY("Godly");

        final String configKey;

        LootTier(String configKey) {
            this.configKey = configKey;
        }
    }

    public static final class SkywarsTypeConfig {
        private final String name;
        private final ItemStack icon;
        private final Map<LootTier, LootTierPool> pools;

        public SkywarsTypeConfig(String name, ItemStack icon, Map<LootTier, LootTierPool> pools) {
            this.name = name;
            this.icon = icon;
            this.pools = Collections.unmodifiableMap(new EnumMap<>(pools));
        }

        public String getName() {
            return name;
        }

        public ItemStack getIcon() {
            return icon.clone();
        }

        public LootTierPool getPool(LootTier tier) {
            return pools.getOrDefault(tier, LootTierPool.EMPTY);
        }
    }

    public static final class LootTierPool {
        static final LootTierPool EMPTY = new LootTierPool(
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList());

        private final List<LootEntry> weapons;
        private final List<LootEntry> armor;
        private final List<LootEntry> misc;
        private final List<LootEntry> blocks;

        public LootTierPool(List<LootEntry> weapons, List<LootEntry> armor,
                            List<LootEntry> misc, List<LootEntry> blocks) {
            this.weapons = weapons;
            this.armor = armor;
            this.misc = misc;
            this.blocks = blocks;
        }

        public List<LootEntry> getWeapons() {
            return weapons;
        }

        public List<LootEntry> getArmor() {
            return armor;
        }

        public List<LootEntry> getMisc() {
            return misc;
        }

        public List<LootEntry> getBlocks() {
            return blocks;
        }
    }

    public static final class LootEntry {
        private final Material material;
        private final short data;
        private final int minAmount;
        private final int maxAmount;
        private final Map<Enchantment, Integer> enchants;

        public LootEntry(Material material, short data, int minAmount, int maxAmount,
                         Map<Enchantment, Integer> enchants) {
            this.material = material;
            this.data = data;
            this.minAmount = minAmount;
            this.maxAmount = maxAmount;
            this.enchants = Collections.unmodifiableMap(new LinkedHashMap<>(enchants));
        }

        public ItemStack create(Random random) {
            int amount = minAmount == maxAmount
                    ? minAmount
                    : minAmount + random.nextInt(maxAmount - minAmount + 1);
            ItemStack item = new ItemStack(material, amount, data);
            for (Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
                item.addUnsafeEnchantment(entry.getKey(), entry.getValue());
            }
            return item;
        }
    }
}
