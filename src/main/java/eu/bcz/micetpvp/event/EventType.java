package eu.bcz.micetpvp.event;

import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public enum EventType {
    SUMO("Sumo", "micetpvp.event.host.sumo", Material.LEASH, true),
    BRACKETS("Brackets", "micetpvp.event.host.brackets", Material.IRON_SWORD, true),
    LMS("LMS", "micetpvp.event.host.lms", Material.TNT, true),
    SKYWARS("Skywars", "micetpvp.event.host.skywars", Material.GRASS, true),
    TOURNAMENT("Tournament", "micetpvp.event.host.tournament", Material.DIAMOND_SWORD, false);

    public static final String ADMIN_PERMISSION = "micetpvp.event.admin";
    public static final String HOST_ALL_PERMISSION = "micetpvp.event.host.*";
    public static final String LATE_JOIN_PERMISSION = "micetpvp.event.join.late";

    private static final List<EventType> ARENA_BOUND_TYPES = Collections.unmodifiableList(
            Arrays.asList(SUMO, BRACKETS, LMS, SKYWARS));

    private final String id;
    private final String hostPermission;
    private final Material iconMaterial;
    private final boolean usesDedicatedArena;

    EventType(String id, String hostPermission, Material iconMaterial, boolean usesDedicatedArena) {
        this.id = id;
        this.hostPermission = hostPermission;
        this.iconMaterial = iconMaterial;
        this.usesDedicatedArena = usesDedicatedArena;
    }

    public String getId() {
        return id;
    }

    public String getHostPermission() {
        return hostPermission;
    }

    public Material getIconMaterial() {
        return iconMaterial;
    }

    public ItemStack getIcon() {
        return new ItemStack(iconMaterial);
    }

    public boolean usesDedicatedArena() {
        return usesDedicatedArena;
    }

    public String getMenuNameKey() {
        return "menu.event-" + id.toLowerCase(Locale.ROOT);
    }

    public String getMenuDescriptionKey() {
        return getMenuNameKey() + "-description";
    }

    public boolean canHostPublic(CommandSender sender) {
        if (sender == null) {
            return false;
        }
        return sender.isOp()
                || sender.hasPermission(ADMIN_PERMISSION)
                || sender.hasPermission(HOST_ALL_PERMISSION)
                || sender.hasPermission(hostPermission);
    }

    public static boolean canHostAnyPublic(CommandSender sender) {
        if (sender == null) {
            return false;
        }
        if (sender.isOp() || sender.hasPermission(ADMIN_PERMISSION) || sender.hasPermission(HOST_ALL_PERMISSION)) {
            return true;
        }
        for (EventType type : values()) {
            if (sender.hasPermission(type.hostPermission)) {
                return true;
            }
        }
        return false;
    }

    public static EventType byId(String id) {
        if (id == null) {
            return null;
        }
        String trimmed = id.trim();
        for (EventType type : values()) {
            if (type.id.equalsIgnoreCase(trimmed) || type.name().equalsIgnoreCase(trimmed)) {
                return type;
            }
        }
        return null;
    }

    public static List<EventType> getArenaBoundTypes() {
        return ARENA_BOUND_TYPES;
    }
}
