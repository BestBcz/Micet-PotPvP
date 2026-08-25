package eu.bcz.micetpvp.leaderboard;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.events.PacketListener;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import net.minecraft.server.v1_7_R4.EnumEntityUseAction;
import net.minecraft.server.v1_7_R4.PacketPlayInUseEntity;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

/**
 * Optional HolographicDisplays 2.x integration. Reflection is intentional: the
 * Practice jar must remain loadable when HolographicDisplays is not installed,
 * and the HolographicDisplays API jar must never be shaded into this plugin.
 */
public final class LeaderboardHologramHandler implements Listener {

    private static final String ROOT = "LeaderboardHolograms";
    private static final String BOARDS_PATH = ROOT + ".Boards";
    private static final Pattern VALID_BOARD_ID = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    private static final String DEFAULT_ENTRY_FORMAT = "{rank_color}#{rank} &f{name} &7- &a{elo} ELO";
    private static final String DEFAULT_EMPTY_FORMAT = "&7#{rank} ---";
    private static final String DEFAULT_SEPARATOR = "&8&m------------------------";
    private static final String DEFAULT_FOOTER = "&7Refresh: &f{refresh_seconds}s";
    private static final String DEFAULT_ROTATING_TITLE = "&b&l{kit} &7- &fTop 10";
    private static final String DEFAULT_SWITCH_HINT = "&7Left-click: Previous &8| &7Right-click: Next";
    private static final long CLICK_ACTION_TTL_NANOS = 1_000_000_000L;
    private static final long NANOS_PER_TICK = 50_000_000L;

    private final MicetPvP plugin;
    private final Map<String, ActiveBoard> activeBoards = new LinkedHashMap<>();
    private final ConcurrentMap<UUID, PendingClick> pendingClicks = new ConcurrentHashMap<>();

    private HolographicDisplaysBridge bridge;
    private BukkitTask refreshTask;
    private PacketListener interactionPacketListener;
    private int refreshTicks;
    private int switchCooldownTicks;
    private int maxEntries;
    private String entryFormat;
    private String emptyFormat;
    private String separator;
    private String footer;
    private String switchHint;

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

        if (!bridge.isTouchSupported()) {
            plugin.getLogger().warning("HolographicDisplays touch API is unavailable; rotating leaderboard holograms are disabled.");
        }

        reloadFromConfig();
    }

    public void reloadFromConfig() {
        stopRefreshTask();
        deleteActiveBoards();
        pendingClicks.clear();

        if (bridge == null || !plugin.getConfig().getBoolean(ROOT + ".Enabled", true)) {
            unregisterInteractionListeners();
            return;
        }

        refreshTicks = Math.max(20, plugin.getConfig().getInt(ROOT + ".RefreshTicks", 200));
        switchCooldownTicks = Math.max(0, plugin.getConfig().getInt(ROOT + ".SwitchCooldownTicks", 10));
        maxEntries = Math.max(1, Math.min(10, plugin.getConfig().getInt(ROOT + ".MaxEntries", 10)));
        entryFormat = plugin.getConfig().getString(ROOT + ".EntryFormat", DEFAULT_ENTRY_FORMAT);
        emptyFormat = plugin.getConfig().getString(ROOT + ".EmptyFormat", DEFAULT_EMPTY_FORMAT);
        separator = plugin.getConfig().getString(ROOT + ".Separator", DEFAULT_SEPARATOR);
        footer = plugin.getConfig().getString(ROOT + ".Footer", DEFAULT_FOOTER);
        switchHint = plugin.getConfig().getString(ROOT + ".SwitchHint", DEFAULT_SWITCH_HINT);

        ConfigurationSection boardsSection = plugin.getConfig().getConfigurationSection(BOARDS_PATH);
        if (boardsSection != null) {
            for (String id : boardsSection.getKeys(false)) {
                loadBoard(id, boardsSection.getConfigurationSection(id));
            }
        }

        if (hasActiveRotatingBoard()) {
            registerInteractionListeners();
        } else {
            unregisterInteractionListeners();
        }

        if (!activeBoards.isEmpty()) {
            refreshBoards();
            refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, refreshTicks, refreshTicks);
        }
    }

    public void shutdown() {
        stopRefreshTask();
        deleteActiveBoards();
        unregisterInteractionListeners();
        pendingClicks.clear();
        bridge = null;
    }

    public boolean isHookAvailable() {
        return bridge != null;
    }

    public boolean isRunning() {
        return refreshTask != null;
    }

    public boolean isTouchAvailable() {
        return bridge != null && bridge.isTouchSupported();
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

    public void saveRotatingBoard(String id, Location location) {
        if (!isTouchAvailable()) {
            throw new IllegalStateException("HolographicDisplays touch API is not available.");
        }

        List<KitType> rankedKits = getRankedKitTypes();
        if (rankedKits.isEmpty()) {
            throw new IllegalStateException("No kits currently support ranked ELO.");
        }

        saveBoard(id, BoardType.ROTATING, rankedKits.get(0), location);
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
            String source;
            if (board.type == BoardType.GLOBAL) {
                source = "GLOBAL";
            } else if (board.type == BoardType.ROTATING) {
                source = "ROTATING (current: " + board.currentKitType.getId() + ")";
            } else {
                source = board.kitType.getId();
            }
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
        if (type == BoardType.KIT) {
            section.set("Kit", kitType.getId());
        } else if (type == BoardType.ROTATING) {
            section.set("StartKit", kitType.getId());
        }
        section.set("Title", defaultTitle(type, kitType));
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
        KitType currentKitType = null;
        if (type == BoardType.KIT) {
            kitType = KitType.byId(section.getString("Kit", ""));
            if (kitType == null || !kitType.isSupportsRanked()) {
                warnInvalidBoard(id, "unknown or non-ranked Kit");
                return;
            }
        } else if (type == BoardType.ROTATING) {
            if (!bridge.isTouchSupported()) {
                warnInvalidBoard(id, "HolographicDisplays touch API is unavailable");
                return;
            }

            List<KitType> rankedKits = getRankedKitTypes();
            if (rankedKits.isEmpty()) {
                warnInvalidBoard(id, "no Kits support ranked ELO");
                return;
            }

            String startKitId = section.getString("StartKit", "");
            currentKitType = findKitById(rankedKits, startKitId);
            if (currentKitType == null) {
                if (!startKitId.isEmpty()) {
                    warnInvalidStartKit(id, startKitId, rankedKits.get(0));
                }
                currentKitType = rankedKits.get(0);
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
        String title = section.getString("Title", defaultTitle(type,
                type == BoardType.ROTATING ? currentKitType : kitType));

        Object hologram = null;
        try {
            hologram = bridge.createHologram(plugin, location);
            ActiveBoard board = new ActiveBoard(id, type, kitType, currentKitType, location, title, hologram);
            if (type == BoardType.ROTATING) {
                board.touchHandler = bridge.createTouchHandler(player -> handleBoardTouch(board, player));
            }
            for (String line : buildLines(board)) {
                Object textLine = bridge.appendTextLine(hologram, line);
                if (board.touchHandler != null) {
                    bridge.setTouchHandler(textLine, board.touchHandler);
                }
                board.textLines.add(textLine);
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
            refreshBoard(board);
        }
    }

    private void refreshBoard(ActiveBoard board) {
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

    private List<String> buildLines(ActiveBoard board) {
        List<String> lines = new ArrayList<>(maxEntries + (board.type == BoardType.ROTATING ? 4 : 3));
        String renderedTitle = board.title;
        if (board.type == BoardType.ROTATING) {
            renderedTitle = renderedTitle.replace("{kit}", board.currentKitType.getDisplayName());
        }
        lines.add(color(renderedTitle));
        lines.add(color(separator));

        KitType rankingKit = board.type == BoardType.ROTATING ? board.currentKitType : board.kitType;
        Map<String, Integer> ranking = plugin.getEloHandler().topElo(rankingKit);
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
        if (board.type == BoardType.ROTATING) {
            lines.add(color(switchHint));
        }
        return lines;
    }

    private void registerInteractionListeners() {
        if (interactionPacketListener != null) {
            return;
        }

        interactionPacketListener = new PacketAdapter(plugin, ListenerPriority.LOWEST,
                PacketType.Play.Client.USE_ENTITY) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                PacketPlayInUseEntity packet = (PacketPlayInUseEntity) event.getPacket().getHandle();
                EnumEntityUseAction action = packet.c();
                ClickDirection direction;
                if (action == EnumEntityUseAction.ATTACK) {
                    direction = ClickDirection.PREVIOUS;
                } else if (action == EnumEntityUseAction.INTERACT) {
                    direction = ClickDirection.NEXT;
                } else if (action == null) {
                    // mSpigot consumes 1.8+ INTERACT_AT data but cannot represent the
                    // action in the 1.7 enum. ProtocolLib's enum converter throws on
                    // that null value, so handle the known modern-client action here.
                    direction = ClickDirection.NEXT;
                } else {
                    return;
                }

                pendingClicks.put(event.getPlayer().getUniqueId(),
                        new PendingClick(direction, System.nanoTime()));
            }
        };

        ProtocolLibrary.getProtocolManager().addPacketListener(interactionPacketListener);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private boolean hasActiveRotatingBoard() {
        for (ActiveBoard board : activeBoards.values()) {
            if (board.type == BoardType.ROTATING) {
                return true;
            }
        }
        return false;
    }

    private void unregisterInteractionListeners() {
        if (interactionPacketListener != null) {
            ProtocolLibrary.getProtocolManager().removePacketListener(interactionPacketListener);
            interactionPacketListener = null;
        }
        HandlerList.unregisterAll(this);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        pendingClicks.remove(event.getPlayer().getUniqueId());
    }

    private void handleBoardTouch(ActiveBoard board, Player player) {
        PendingClick pendingClick = pendingClicks.remove(player.getUniqueId());
        if (pendingClick == null || System.nanoTime() - pendingClick.createdAtNanos > CLICK_ACTION_TTL_NANOS) {
            return;
        }

        Runnable switchTask = () -> switchBoard(board, pendingClick.direction);
        if (Bukkit.isPrimaryThread()) {
            switchTask.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, switchTask);
        }
    }

    private void switchBoard(ActiveBoard board, ClickDirection direction) {
        if (board.type != BoardType.ROTATING || activeBoards.get(board.id) != board) {
            return;
        }

        long now = System.nanoTime();
        long cooldownNanos = switchCooldownTicks * NANOS_PER_TICK;
        if (cooldownNanos > 0 && now - board.lastSwitchNanos < cooldownNanos) {
            return;
        }

        List<KitType> rankedKits = getRankedKitTypes();
        if (rankedKits.size() < 2) {
            return;
        }

        int currentIndex = indexOfKit(rankedKits, board.currentKitType);
        if (currentIndex < 0) {
            currentIndex = 0;
        }

        int offset = direction == ClickDirection.PREVIOUS ? -1 : 1;
        int nextIndex = Math.floorMod(currentIndex + offset, rankedKits.size());
        board.currentKitType = rankedKits.get(nextIndex);
        board.lastSwitchNanos = now;
        refreshBoard(board);
    }

    private static List<KitType> getRankedKitTypes() {
        List<KitType> rankedKits = new ArrayList<>();
        for (KitType kitType : KitType.getAllTypes()) {
            if (kitType.isSupportsRanked()) {
                rankedKits.add(kitType);
            }
        }
        rankedKits.sort(Comparator.comparingInt(KitType::getSort));
        return rankedKits;
    }

    private static KitType findKitById(List<KitType> kitTypes, String id) {
        if (id == null) {
            return null;
        }
        for (KitType kitType : kitTypes) {
            if (kitType.getId().equalsIgnoreCase(id)) {
                return kitType;
            }
        }
        return null;
    }

    private static int indexOfKit(List<KitType> kitTypes, KitType target) {
        for (int index = 0; index < kitTypes.size(); index++) {
            if (kitTypes.get(index).getId().equalsIgnoreCase(target.getId())) {
                return index;
            }
        }
        return -1;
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

    private void warnInvalidStartKit(String id, String startKitId, KitType fallback) {
        plugin.getLogger().warning("Leaderboard hologram '" + id + "' has invalid StartKit '"
                + startKitId + "'; using '" + fallback.getId() + "'.");
    }

    private static String defaultTitle(BoardType type, KitType kitType) {
        if (type == BoardType.GLOBAL) {
            return "&b&lGlobal ELO &7- &fTop 10";
        }
        if (type == BoardType.ROTATING) {
            return DEFAULT_ROTATING_TITLE;
        }
        return "&b&l" + kitType.getDisplayName() + " &7- &fTop 10";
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
        KIT,
        ROTATING
    }

    private enum ClickDirection {
        PREVIOUS,
        NEXT
    }

    private static final class PendingClick {
        private final ClickDirection direction;
        private final long createdAtNanos;

        private PendingClick(ClickDirection direction, long createdAtNanos) {
            this.direction = direction;
            this.createdAtNanos = createdAtNanos;
        }
    }

    private static final class ActiveBoard {
        private final String id;
        private final BoardType type;
        private final KitType kitType;
        private KitType currentKitType;
        private final Location location;
        private final String title;
        private final Object hologram;
        private final List<Object> textLines = new ArrayList<>();
        private final List<String> lastLines = new ArrayList<>();
        private Object touchHandler;
        private long lastSwitchNanos;

        private ActiveBoard(String id, BoardType type, KitType kitType, KitType currentKitType, Location location,
                            String title, Object hologram) {
            this.id = id;
            this.type = type;
            this.kitType = kitType;
            this.currentKitType = currentKitType;
            this.location = location;
            this.title = title;
            this.hologram = hologram;
        }
    }

    @FunctionalInterface
    private interface TouchCallback {
        void onTouch(Player player);
    }

    private static final class HolographicDisplaysBridge {
        private final Method createHologram;
        private final Method appendTextLine;
        private final Method setText;
        private final Method deleteHologram;
        private final Class<?> touchHandlerClass;
        private final Method setTouchHandler;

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

            Class<?> resolvedTouchHandler = null;
            Method resolvedSetTouchHandler = null;
            try {
                resolvedTouchHandler = Class.forName(
                        "com.gmail.filoghost.holographicdisplays.api.handler.TouchHandler", true, classLoader);
                resolvedSetTouchHandler = textLineClass.getMethod("setTouchHandler", resolvedTouchHandler);
            } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            }
            touchHandlerClass = resolvedTouchHandler;
            setTouchHandler = resolvedSetTouchHandler;
        }

        private boolean isTouchSupported() {
            return touchHandlerClass != null && setTouchHandler != null;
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

        private Object createTouchHandler(TouchCallback callback) {
            if (!isTouchSupported()) {
                throw new IllegalStateException("HolographicDisplays touch API is unavailable.");
            }
            return Proxy.newProxyInstance(touchHandlerClass.getClassLoader(),
                    new Class<?>[] { touchHandlerClass }, (proxy, method, args) -> {
                        if ("onTouch".equals(method.getName()) && args != null && args.length == 1
                                && args[0] instanceof Player) {
                            callback.onTouch((Player) args[0]);
                            return null;
                        }
                        if ("toString".equals(method.getName())) {
                            return "MicetPvPLeaderboardTouchHandler";
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("equals".equals(method.getName())) {
                            return proxy == args[0];
                        }
                        return null;
                    });
        }

        private void setTouchHandler(Object textLine, Object touchHandler) throws ReflectiveOperationException {
            setTouchHandler.invoke(textLine, touchHandler);
        }

        private void deleteHologram(Object hologram) throws ReflectiveOperationException {
            deleteHologram.invoke(hologram);
        }
    }
}
