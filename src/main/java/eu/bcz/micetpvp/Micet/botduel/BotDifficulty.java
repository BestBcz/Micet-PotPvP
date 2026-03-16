package eu.bcz.micetpvp.Micet.botduel;

import org.bukkit.ChatColor;
import org.bukkit.Material;

public enum BotDifficulty {

    NOOB("noob", ChatColor.YELLOW + "Noob", Material.STAINED_CLAY, (byte) 4,
            ChatColor.GRAY + "Slower aim, fewer item combos,",
            ChatColor.GRAY + "and less precise melee timing."),
    NORMAL("normal", ChatColor.AQUA + "Normal", Material.STAINED_CLAY, (byte) 3,
            ChatColor.GRAY + "The current default MineralBot",
            ChatColor.GRAY + "difficulty and behavior profile."),
    PRO("pro", ChatColor.RED + "Pro", Material.STAINED_CLAY, (byte) 14,
            ChatColor.GRAY + "Faster aim, cleaner movement,",
            ChatColor.GRAY + "and more aggressive utility usage.");

    private final String id;
    private final String displayName;
    private final Material material;
    private final byte data;
    private final String[] description;

    BotDifficulty(String id, String displayName, Material material, byte data, String... description) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        this.data = data;
        this.description = description;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getMaterial() {
        return material;
    }

    public byte getData() {
        return data;
    }

    public String[] getDescription() {
        return description;
    }

    public String getFormattedName() {
        return ChatColor.stripColor(displayName);
    }

    public static BotDifficulty fromId(String id) {
        for (BotDifficulty difficulty : values()) {
            if (difficulty.id.equalsIgnoreCase(id)) {
                return difficulty;
            }
        }

        return NORMAL;
    }
}
