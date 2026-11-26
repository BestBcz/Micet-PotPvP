package eu.bcz.micetpvp.leaderboard;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.events.PacketListener;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.util.ItemListener;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import net.minecraft.server.v1_7_R4.EnumEntityUseAction;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayInUseEntity;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

/**
 * Optional HolographicDisplays 2.x integration. Reflection is intentional: the
 * Practice jar must remain loadable when HolographicDisplays is not installed,
 * and the HolographicDisplays API jar must never be shaded into this plugin.
 *
 * Rotating boards intentionally avoid HolographicDisplays' TouchHandler API:
 * on 1.7.10 cores TouchHandler spawns TouchSlime entities riding WitherSkulls
 * at visible hologram height (rendered visibly to 1.8 clients) and suffers from
 * narrow 0.5-block hitboxes and tracking desyncs. Instead, rotating boards use
 * self-managed, WitherSkull-free packet hitboxes paired with billboard raycast
 * fallback.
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
    private static final long NANOS_PER_TICK = 50_000_000L;
    private static final long PLAYER_CLICK_DEDUP_NANOS = 150_000_000L;
    private static final long OTHER_ENTITY_CLICK_SUPPRESS_NANOS = 120_000_000L;
    private static final int LOBBY_ITEM_SUPPRESS_MS = 250;
    private static final double HITBOX_SPAWN_RANGE_SQ = 48.0D * 48.0D;
    private static final double HITBOX_DESPAWN_RANGE_SQ = 64.0D * 64.0D;
    private static final double DEFAULT_LINE_HEIGHT = 0.25D;

    private static final Field USE_ENTITY_ID_FIELD = requireField(PacketPlayInUseEntity.class, "a");

    private final MicetPvP plugin;
    private final BiConsumer<Player, Packet> packetSender;
    private final Map<String, ActiveBoard> activeBoards = new LinkedHashMap<>();
    private final ConcurrentMap<Integer, ActiveBoard> entityIdToBoard = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, Long> lastBoardClickNanos = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, Long> lastOtherEntityClickNanos = new ConcurrentHashMap<>();

    private HolographicDisplaysBridge bridge;
    private BukkitTask refreshTask;
    private BukkitTask hitboxSyncTask;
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
        this(plugin, RotatingBoardHitbox::sendPacket);
    }

    LeaderboardHologramHandler(MicetPvP plugin, BiConsumer<Player, Packet> packetSender) {
        this.plugin = plugin;
        this.packetSender = packetSender;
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
        stopTasks();
        deleteActiveBoards();
        lastBoardClickNanos.clear();
        lastOtherEntityClickNanos.clear();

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
            syncHitboxesForAllOnlinePlayers();
            hitboxSyncTask = Bukkit.getScheduler().runTaskTimer(plugin, this::syncHitboxesForAllOnlinePlayers, 20L, 20L);
        } else {
            unregisterInteractionListeners();
        }

        if (!activeBoards.isEmpty()) {
            refreshBoards();
            refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshBoards, refreshTicks, refreshTicks);
        }
    }

    public void shutdown() {
        stopTasks();
        deleteActiveBoards();
        unregisterInteractionListeners();
        lastBoardClickNanos.clear();
        lastOtherEntityClickNanos.clear();
        bridge = null;
    }

    public boolean isHookAvailable() {
        return bridge != null;
    }

    public boolean isRunning() {
        return refreshTask != null;
    }

    public boolean isTouchAvailable() {
        return isHookAvailable();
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
        if (!isHookAvailable()) {
            throw new IllegalStateException("HolographicDisplays is not available.");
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
            List<String> lines = buildLines(board);
            for (String line : lines) {
                Object textLine = bridge.appendTextLine(hologram, line);
                board.textLines.add(textLine);
                board.lastLines.add(line);
            }
            if (type == BoardType.ROTATING) {
                double height = bridge.getHeight(hologram, lines.size() * DEFAULT_LINE_HEIGHT);
                board.hitbox = new RotatingBoardHitbox(location, height);
                for (int entityId : board.hitbox.getAllEntityIds()) {
                    entityIdToBoard.put(entityId, board);
                }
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
                handleUseEntityPacket(event);
            }
        };

        ProtocolLibrary.getProtocolManager().addPacketListener(interactionPacketListener);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void handleUseEntityPacket(PacketEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }

        PacketPlayInUseEntity packet = (PacketPlayInUseEntity) event.getPacket().getHandle();
        int entityId;
        try {
            entityId = USE_ENTITY_ID_FIELD.getInt(packet);
        } catch (IllegalAccessException e) {
            return;
        }

        long now = System.nanoTime();
        ActiveBoard board = entityIdToBoard.get(entityId);
        if (board == null) {
            lastOtherEntityClickNanos.put(player.getUniqueId(), now);
            return;
        }

        // Always intercept clicks targeting our synthetic packet hitboxes so mSpigot
        // never attempts a world lookup or drops 1.8 INTERACT_AT silently.
        event.setCancelled(true);

        EnumEntityUseAction action = packet.c();
        ClickDirection direction;
        if (action == EnumEntityUseAction.ATTACK) {
            direction = ClickDirection.PREVIOUS;
        } else if (action == EnumEntityUseAction.INTERACT || action == null) {
            // mSpigot consumes 1.8+ INTERACT_AT data and leaves packet.c() == null.
            direction = ClickDirection.NEXT;
        } else {
            return;
        }

        if (direction == ClickDirection.NEXT) {
            ItemListener.addButtonCooldown(player, LOBBY_ITEM_SUPPRESS_MS);
        }

        if (!claimPlayerClickWindow(player.getUniqueId(), now)) {
            return;
        }

        scheduleBoardSwitch(board, player, direction);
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

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        ClickDirection direction;
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            direction = ClickDirection.NEXT;
        } else if (action == Action.LEFT_CLICK_BLOCK || action == Action.LEFT_CLICK_AIR) {
            direction = ClickDirection.PREVIOUS;
        } else {
            return;
        }

        Player player = event.getPlayer();
        if (!canRaycastBoard(player)) {
            return;
        }

        ActiveBoard hitBoard = raycastRotatingBoard(player);
        if (hitBoard == null) {
            return;
        }

        if (direction == ClickDirection.NEXT) {
            ItemListener.addButtonCooldown(player, LOBBY_ITEM_SUPPRESS_MS);
        }
        event.setCancelled(true);

        long now = System.nanoTime();
        if (!claimPlayerClickWindow(player.getUniqueId(), now)) {
            return;
        }

        switchBoard(hitBoard, direction);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerAnimation(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) {
            return;
        }

        Player player = event.getPlayer();
        if (!canRaycastBoard(player)) {
            return;
        }

        long now = System.nanoTime();
        Long lastOther = lastOtherEntityClickNanos.get(player.getUniqueId());
        if (lastOther != null && (now - lastOther) < OTHER_ENTITY_CLICK_SUPPRESS_NANOS) {
            return;
        }

        ActiveBoard hitBoard = raycastRotatingBoard(player);
        if (hitBoard == null) {
            return;
        }

        if (!claimPlayerClickWindow(player.getUniqueId(), now)) {
            return;
        }

        switchBoard(hitBoard, ClickDirection.PREVIOUS);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        scheduleHitboxSync(event.getPlayer(), 5L, true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        clearViewerFromAllBoards(event.getPlayer().getUniqueId());
        scheduleHitboxSync(event.getPlayer(), 5L, true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        clearViewerFromAllBoards(event.getPlayer().getUniqueId());
        scheduleHitboxSync(event.getPlayer(), 2L, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from == null || to == null) {
            return;
        }
        if (from.getWorld() != to.getWorld()) {
            clearViewerFromAllBoards(event.getPlayer().getUniqueId());
            scheduleHitboxSync(event.getPlayer(), 2L, true);
        } else if (from.distanceSquared(to) > 256.0D) {
            scheduleHitboxSync(event.getPlayer(), 2L, true);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        lastBoardClickNanos.remove(uuid);
        lastOtherEntityClickNanos.remove(uuid);
        clearViewerFromAllBoards(uuid);
    }

    private boolean canRaycastBoard(Player player) {
        if (player == null || !player.isOnline() || !hasActiveRotatingBoard()) {
            return false;
        }
        if (player.hasMetadata("Build")) {
            return false;
        }
        LobbyHandler lobbyHandler = plugin.getLobbyHandler();
        if (lobbyHandler != null && !lobbyHandler.isInLobby(player)) {
            return false;
        }
        if (PlayerUtils.hasOwnInventoryOpen(player)) {
            return false;
        }
        return !Menu.getCurrentlyOpenedMenus().containsKey(player.getName());
    }

    private ActiveBoard raycastRotatingBoard(Player player) {
        Location eye = player.getEyeLocation();
        ActiveBoard closest = null;
        double closestDistance = Double.MAX_VALUE;

        for (ActiveBoard board : activeBoards.values()) {
            if (board.type != BoardType.ROTATING || board.hitbox == null) {
                continue;
            }
            double dist = board.hitbox.intersectBillboard(eye, RotatingBoardHitbox.MAX_RAYCAST_DISTANCE);
            if (dist >= 0.0D && dist < closestDistance) {
                closest = board;
                closestDistance = dist;
            }
        }
        return closest;
    }

    private boolean claimPlayerClickWindow(UUID playerUuid, long now) {
        final boolean[] claimed = { false };
        lastBoardClickNanos.compute(playerUuid, (uuid, previous) -> {
            if (previous != null && (now - previous) < PLAYER_CLICK_DEDUP_NANOS) {
                return previous;
            }
            claimed[0] = true;
            return now;
        });
        return claimed[0];
    }

    private void scheduleBoardSwitch(ActiveBoard board, Player player, ClickDirection direction) {
        Runnable task = () -> {
            if (!player.isOnline()) {
                return;
            }
            LobbyHandler lobbyHandler = plugin.getLobbyHandler();
            if (lobbyHandler != null && !lobbyHandler.isInLobby(player)) {
                return;
            }
            switchBoard(board, direction);
        };
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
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

    private void scheduleHitboxSync(Player player, long delayTicks, boolean forceRespawn) {
        if (!hasActiveRotatingBoard()) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                syncHitboxesForPlayer(player, forceRespawn);
            }
        }, delayTicks);
    }

    private void syncHitboxesForAllOnlinePlayers() {
        if (!hasActiveRotatingBoard()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            syncHitboxesForPlayer(player, false);
        }
        pruneOfflineViewers();
    }

    void syncHitboxesForPlayer(Player player, boolean forceRespawn) {
        UUID uuid = player.getUniqueId();
        Location playerLoc = player.getLocation();

        for (ActiveBoard board : activeBoards.values()) {
            if (board.type != BoardType.ROTATING || board.hitbox == null) {
                continue;
            }

            boolean sameWorld = playerLoc.getWorld() != null && playerLoc.getWorld().equals(board.location.getWorld());
            int[] existing = board.viewerEntityIds.get(uuid);

            if (!sameWorld) {
                if (existing != null) {
                    board.viewerEntityIds.remove(uuid);
                    board.hitbox.destroyFor(player, existing, packetSender);
                }
                continue;
            }

            double distSq = playerLoc.distanceSquared(board.location);
            if (existing == null) {
                if (distSq <= HITBOX_SPAWN_RANGE_SQ) {
                    int[] spawned = board.hitbox.spawnFor(player, packetSender);
                    board.viewerEntityIds.put(uuid, spawned);
                }
            } else if (distSq > HITBOX_DESPAWN_RANGE_SQ) {
                board.viewerEntityIds.remove(uuid);
                board.hitbox.destroyFor(player, existing, packetSender);
            } else if (forceRespawn) {
                board.hitbox.destroyFor(player, existing, packetSender);
                int[] spawned = board.hitbox.spawnFor(player, packetSender);
                board.viewerEntityIds.put(uuid, spawned);
            }
        }
    }

    private void pruneOfflineViewers() {
        for (ActiveBoard board : activeBoards.values()) {
            if (board.viewerEntityIds.isEmpty()) {
                continue;
            }
            Iterator<UUID> iterator = board.viewerEntityIds.keySet().iterator();
            while (iterator.hasNext()) {
                Player player = Bukkit.getPlayer(iterator.next());
                if (player == null || !player.isOnline()) {
                    iterator.remove();
                }
            }
        }
    }

    private void clearViewerFromAllBoards(UUID playerUuid) {
        for (ActiveBoard board : activeBoards.values()) {
            board.viewerEntityIds.remove(playerUuid);
        }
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

    private void stopTasks() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        if (hitboxSyncTask != null) {
            hitboxSyncTask.cancel();
            hitboxSyncTask = null;
        }
    }

    private void deleteActiveBoards() {
        for (ActiveBoard board : activeBoards.values()) {
            if (board.hitbox != null) {
                for (Map.Entry<UUID, int[]> entry : board.viewerEntityIds.entrySet()) {
                    Player viewer = Bukkit.getPlayer(entry.getKey());
                    if (viewer != null && viewer.isOnline()) {
                        board.hitbox.destroyFor(viewer, entry.getValue(), packetSender);
                    }
                }
                board.viewerEntityIds.clear();
            }
            if (bridge != null) {
                try {
                    bridge.deleteHologram(board.hologram);
                } catch (ReflectiveOperationException exception) {
                    plugin.getLogger().warning("Could not delete leaderboard hologram '" + board.id + "': "
                            + rootMessage(exception));
                }
            }
        }
        activeBoards.clear();
        entityIdToBoard.clear();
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

    private static Field requireField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    enum BoardType {
        GLOBAL,
        KIT,
        ROTATING
    }

    enum ClickDirection {
        PREVIOUS,
        NEXT
    }

    static final class ActiveBoard {
        final String id;
        final BoardType type;
        final KitType kitType;
        KitType currentKitType;
        final Location location;
        final String title;
        final Object hologram;
        final List<Object> textLines = new ArrayList<>();
        final List<String> lastLines = new ArrayList<>();
        final Map<UUID, int[]> viewerEntityIds = new HashMap<>();
        RotatingBoardHitbox hitbox;
        long lastSwitchNanos;

        ActiveBoard(String id, BoardType type, KitType kitType, KitType currentKitType, Location location,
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

    private static final class HolographicDisplaysBridge {
        private final Method createHologram;
        private final Method appendTextLine;
        private final Method setText;
        private final Method deleteHologram;
        private final Method getHeight;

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

            Method resolvedGetHeight = null;
            try {
                resolvedGetHeight = hologramClass.getMethod("getHeight");
            } catch (NoSuchMethodException ignored) {
            }
            getHeight = resolvedGetHeight;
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

        private double getHeight(Object hologram, double fallback) {
            if (getHeight != null && hologram != null) {
                try {
                    Object value = getHeight.invoke(hologram);
                    if (value instanceof Number) {
                        double measured = ((Number) value).doubleValue();
                        if (measured > 0.1D) {
                            return measured;
                        }
                    }
                } catch (ReflectiveOperationException ignored) {
                }
            }
            return fallback;
        }

        private void deleteHologram(Object hologram) throws ReflectiveOperationException {
            deleteHologram.invoke(hologram);
        }
    }
}
