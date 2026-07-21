package eu.bcz.micetpvp.leaderboard;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Optional HolographicDisplays 2.x integration. Reflection is intentional: the
 * Practice jar must remain loadable when HolographicDisplays is not installed,
 * and the HolographicDisplays API jar must never be shaded into this plugin.
 */
public final class LeaderboardHologramHandler {

    private static final String ROOT = "LeaderboardHolograms";
    private static final String BOARDS_PATH = ROOT + ".Boards";
    private static final Pattern VALID_BOARD_ID = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    private static final String DEFAULT_ENTRY_FORMAT = "{rank_color}#{rank} &f{name} &7- &a{elo} ELO";
    private static final String DEFAULT_EMPTY_FORMAT = "&7#{rank} ---";
    private static final String DEFAULT_SEPARATOR = "&8&m------------------------";
    private static final String DEFAULT_FOOTER = "&7Refresh: &f{refresh_seconds}s";

    private final MicetPvP plugin;
    private final Map<String, ActiveBoard> activeBoards = new LinkedHashMap<>();

    private HolographicDisplaysBridge bridge;
    private BukkitTask refreshTask;
    private int refreshTicks;
    private int maxEntries;
    private String entryFormat;
    private String emptyFormat;
    private String separator;
    private String footer;

    public LeaderboardHologramHandler(MicetPvP plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Plugin holographicDisplays = Bukkit.getPluginManager().getPlugin("HolographicDisplays");
        if (holographicDisplays == null || !holographicDisplays.isEnabled()) {
            plugin.getLogger().info("HolographicDisplays not found; leaderboard holograms are disabled.");
            return;
        }

        try {
            bridge = new HolographicDisplaysBridge(holographicDisplays);
        } catch (ReflectiveOperationException exception) {
            plugin.getLogger().severe("Unsupported HolographicDisplays API; leaderboard holograms are disabled.");
            exception.printStackTrace();
            return;
        }

        Plugin patch = Bukkit.getPluginManager().getPlugin("HolographicDisplaysPatch");
        String patchStatus = patch != null && patch.isEnabled()
                ? " with HolographicDisplaysPatch " + patch.getDescription().getVersion()
                : "";
        plugin.getLogger().info("Hooked HolographicDisplays "
                + holographicDisplays.getDescription().getVersion() + patchStatus + ".");

        reloadFromConfig();
    }

    public void reloadFromConfig() {
        stopRefreshTask();
        deleteActiveBoards();

        if (bridge == null || !plugin.getConfig().getBoolean(ROOT + ".Enabled", true)) {
            return;
        }

        refreshTicks = Math.max(20, plugin.getConfig().getInt(ROOT + ".RefreshTicks", 200));
        maxEntries = Math.max(1, Math.min(10, plugin.getConfig().getInt(ROOT + ".MaxEntries", 10)));
        entryFormat = plugin.getConfig().getString(ROOT + ".EntryFormat", DEFAULT_ENTRY_FORMAT);
        emptyFormat = plugin.getConfig().getString(ROOT + ".EmptyFormat", DEFAULT_EMPTY_FORMAT);
        separator = plugin.getConfig().getString(ROOT + ".Separator", DEFAULT_SEPARATOR);
        footer = plugin.getConfig().getString(ROOT + ".Footer", DEFAULT_FOOTER);

        ConfigurationSection boardsSection = plugin.getConfig().getConfigurationSection(BOARDS_PATH);
        if (boardsSection != null) {
            for (String id : boardsSection.getKeys(false)) {
                loadBoard(id, boardsSection.getConfigurationSection(id));
            }
        }

        if (!activeBoards.isEmpty()) {
            refreshBoards();
            refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, refreshTicks, refreshTicks);
        }
    }

    public void shutdown() {
        stopRefreshTask();
        deleteActiveBoards();
        bridge = null;
    }

    public boolean isHookAvailable() {
        return bridge != null;
    }

    public boolean isRunning() {
        return refreshTask != null;
    }

    public void saveGlobalBoard(String id, Location location) {
        saveBoard(id, BoardType.GLOBAL, null, location);
    }

    public void saveKitBoard(String id, KitType kitType, Location location) {
        if (kitType == null || !kitType.isSupportsRanked()) {
            throw new IllegalArgumentException("This kit does not support ranked ELO.");
        }
        saveBoard(id, BoardType.KIT, kitType, location);
    }

    public boolean removeBoard(String id) {
        if (!isValidBoardId(id) || !plugin.getConfig().contains(BOARDS_PATH + "." + id)) {
            return false;
        }

        plugin.getConfig().set(BOARDS_PATH + "." + id, null);
        plugin.saveConfig();
        reloadFromConfig();
        return true;
    }

    public Collection<String> getBoardDescriptions() {
        List<String> descriptions = new ArrayList<>();
        for (ActiveBoard board : activeBoards.values()) {
            String source = board.type == BoardType.GLOBAL ? "GLOBAL" : board.kitType.getId();
            Location location = board.location;
            descriptions.add(board.id + " -> " + source + " @ " + location.getWorld().getName()
                    + " (" + formatCoordinate(location.getX()) + ", "
                    + formatCoordinate(location.getY()) + ", "
                    + formatCoordinate(location.getZ()) + ")");
        }
        return Collections.unmodifiableList(descriptions);
    }

    public static boolean isValidBoardId(String id) {
        return id != null && VALID_BOARD_ID.matcher(id).matches();
    }

    private void saveBoard(String id, BoardType type, KitType kitType, Location location) {
        if (!isHookAvailable()) {
            throw new IllegalStateException("HolographicDisplays is not available.");
        }
        if (!isValidBoardId(id)) {
            throw new IllegalArgumentException("Board id must use 1-32 letters, numbers, '_' or '-'.");
        }
        if (location == null || location.getWorld() == null) {
            throw new IllegalArgumentException("Board location has no world.");
        }

        String path = BOARDS_PATH + "." + id;
        plugin.getConfig().set(ROOT + ".Enabled", true);
        plugin.getConfig().set(path, null);
        ConfigurationSection section = plugin.getConfig().createSection(path);
        section.set("Type", type.name());
        if (kitType != null) {
            section.set("Kit", kitType.getId());
        }
        section.set("Title", type == BoardType.GLOBAL
                ? "&b&lGlobal ELO &7- &fTop 10"
                : "&b&l" + kitType.getDisplayName() + " &7- &fTop 10");
        section.set("World", location.getWorld().getName());
        section.set("X", location.getX());
        section.set("Y", location.getY());
        section.set("Z", location.getZ());
        plugin.saveConfig();
        reloadFromConfig();
    }

    private void loadBoard(String id, ConfigurationSection section) {
        if (!isValidBoardId(id) || section == null || !section.getBoolean("Enabled", true)) {
            return;
        }

        BoardType type;
        try {
            type = BoardType.valueOf(section.getString("Type", "GLOBAL").toUpperCase());
        } catch (IllegalArgumentException exception) {
            warnInvalidBoard(id, "unknown Type");
            return;
        }

        KitType kitType = null;
        if (type == BoardType.KIT) {
            kitType = KitType.byId(section.getString("Kit", ""));
            if (kitType == null || !kitType.isSupportsRanked()) {
                warnInvalidBoard(id, "unknown or non-ranked Kit");
                return;
            }
        }

        World world = Bukkit.getWorld(section.getString("World", ""));
        if (world == null) {
            warnInvalidBoard(id, "world is not loaded");
            return;
        }

        Location location = new Location(world,
                section.getDouble("X"),
                section.getDouble("Y"),
                section.getDouble("Z"));
        String title = section.getString("Title", type == BoardType.GLOBAL
                ? "&b&lGlobal ELO &7- &fTop 10"
                : "&b&l" + kitType.getDisplayName() + " &7- &fTop 10");

        Object hologram = null;
        try {
            hologram = bridge.createHologram(plugin, location);
            ActiveBoard board = new ActiveBoard(id, type, kitType, location, title, hologram);
            for (String line : buildLines(board)) {
                board.textLines.add(bridge.appendTextLine(hologram, line));
                board.lastLines.add(line);
            }
            activeBoards.put(id, board);
        } catch (ReflectiveOperationException exception) {
            if (hologram != null) {
                try {
                    bridge.deleteHologram(hologram);
                } catch (ReflectiveOperationException ignored) {
                }
            }
            plugin.getLogger().warning("Could not create leaderboard hologram '" + id + "': "
                    + rootMessage(exception));
        }
    }

    private void refreshBoards() {
        for (ActiveBoard board : activeBoards.values()) {
            List<String> newLines = buildLines(board);
            for (int index = 0; index < newLines.size(); index++) {
                String newLine = newLines.get(index);
                if (newLine.equals(board.lastLines.get(index))) {
                    continue;
                }

                try {
                    bridge.setText(board.textLines.get(index), newLine);
                    board.lastLines.set(index, newLine);
                } catch (ReflectiveOperationException exception) {
                    plugin.getLogger().warning("Could not update leaderboard hologram '" + board.id + "': "
                            + rootMessage(exception));
                    break;
                }
            }
        }
    }

    private List<String> buildLines(ActiveBoard board) {
        List<String> lines = new ArrayList<>(maxEntries + 3);
        lines.add(color(board.title));
        lines.add(color(separator));

        Map<String, Integer> ranking = plugin.getEloHandler().topElo(
                board.type == BoardType.GLOBAL ? null : board.kitType);
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(ranking.entrySet());

        for (int index = 0; index < maxEntries; index++) {
            int rank = index + 1;
            String line;
            if (index < entries.size()) {
                Map.Entry<String, Integer> entry = entries.get(index);
                line = entryFormat
                        .replace("{rank_color}", rankColor(rank))
                        .replace("{rank}", String.valueOf(rank))
                        .replace("{name}", entry.getKey())
                        .replace("{elo}", String.valueOf(entry.getValue()));
            } else {
                line = emptyFormat
                        .replace("{rank_color}", rankColor(rank))
                        .replace("{rank}", String.valueOf(rank));
            }
            lines.add(color(line));
        }

        lines.add(color(footer.replace("{refresh_seconds}", String.valueOf(Math.max(1, refreshTicks / 20)))));
        return lines;
    }

    private void stopRefreshTask() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
    }

    private void deleteActiveBoards() {
        if (bridge != null) {
            for (ActiveBoard board : activeBoards.values()) {
                try {
                    bridge.deleteHologram(board.hologram);
                } catch (ReflectiveOperationException exception) {
                    plugin.getLogger().warning("Could not delete leaderboard hologram '" + board.id + "': "
                            + rootMessage(exception));
                }
            }
        }
        activeBoards.clear();
    }

    private void warnInvalidBoard(String id, String reason) {
        plugin.getLogger().warning("Skipping leaderboard hologram '" + id + "': " + reason + ".");
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private static String rankColor(int rank) {
        if (rank == 1) return "&6";
        if (rank == 2) return "&7";
        if (rank == 3) return "&c";
        return "&e";
    }

    private static String formatCoordinate(double coordinate) {
        return String.format(java.util.Locale.US, "%.2f", coordinate);
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof InvocationTargetException && current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private enum BoardType {
        GLOBAL,
        KIT
    }

    private static final class ActiveBoard {
        private final String id;
        private final BoardType type;
        private final KitType kitType;
        private final Location location;
        private final String title;
        private final Object hologram;
        private final List<Object> textLines = new ArrayList<>();
        private final List<String> lastLines = new ArrayList<>();

        private ActiveBoard(String id, BoardType type, KitType kitType, Location location,
                            String title, Object hologram) {
            this.id = id;
            this.type = type;
            this.kitType = kitType;
            this.location = location;
            this.title = title;
            this.hologram = hologram;
        }
    }

    private static final class HolographicDisplaysBridge {
        private final Method createHologram;
        private final Method appendTextLine;
        private final Method setText;
        private final Method deleteHologram;

        private HolographicDisplaysBridge(Plugin holographicDisplays) throws ReflectiveOperationException {
            ClassLoader classLoader = holographicDisplays.getClass().getClassLoader();
            Class<?> apiClass = Class.forName(
                    "com.gmail.filoghost.holographicdisplays.api.HologramsAPI", true, classLoader);
            Class<?> hologramClass = Class.forName(
                    "com.gmail.filoghost.holographicdisplays.api.Hologram", true, classLoader);
            Class<?> textLineClass = Class.forName(
                    "com.gmail.filoghost.holographicdisplays.api.line.TextLine", true, classLoader);

            createHologram = apiClass.getMethod("createHologram", Plugin.class, Location.class);
            appendTextLine = hologramClass.getMethod("appendTextLine", String.class);
            setText = textLineClass.getMethod("setText", String.class);
            deleteHologram = hologramClass.getMethod("delete");
        }

        private Object createHologram(Plugin owner, Location location) throws ReflectiveOperationException {
            return createHologram.invoke(null, owner, location);
        }

        private Object appendTextLine(Object hologram, String text) throws ReflectiveOperationException {
            return appendTextLine.invoke(hologram, text);
        }

        private void setText(Object textLine, String text) throws ReflectiveOperationException {
            setText.invoke(textLine, text);
        }

        private void deleteHologram(Object hologram) throws ReflectiveOperationException {
            deleteHologram.invoke(hologram);
        }
    }
}
