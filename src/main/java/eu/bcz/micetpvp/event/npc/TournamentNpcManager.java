package eu.bcz.micetpvp.event.npc;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.events.PacketListener;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventConfig;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.menu.ActiveEventsMenu;
import eu.bcz.micetpvp.event.menu.TournamentLiveMatchesMenu;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.util.hologram.HolographicDisplaysBridge;
import net.minecraft.server.v1_7_R4.DataWatcher;
import net.minecraft.server.v1_7_R4.MathHelper;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayInUseEntity;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityMetadata;
import net.minecraft.server.v1_7_R4.PacketPlayOutSpawnEntityLiving;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Manages the lobby Tournament NPC (packet-based Player NPC) and its overhead real-time hologram.
 * Reuses HolographicDisplaysBridge when HolographicDisplays is present, and automatically falls back
 * to lightweight 1.8 invisible ArmorStand packets when HolographicDisplays is absent.
 */
public final class TournamentNpcManager implements Listener {

    private static final double SPAWN_RANGE_SQ = 48.0D * 48.0D;
    private static final double DESPAWN_RANGE_SQ = 64.0D * 64.0D;
    private static final double TELEPORT_RESYNC_DIST_SQ = 16.0D * 16.0D;
    private static final long CLICK_COOLDOWN_NANOS = 250_000_000L;
    private static final long JOIN_GRACE_NANOS = 400_000_000L;
    private static final long JOIN_SYNC_DELAY_TICKS = 10L;
    private static final int ARMOR_STAND_TYPE_1_8 = 30;
    private static final double FALLBACK_LINE_SPACING = 0.25D;
    private static final int FALLBACK_MAX_LINE_LENGTH = 64;

    private static final Field USE_ENTITY_ID = requireField(PacketPlayInUseEntity.class, "a");
    private static final Field LIVING_ID = requireField(PacketPlayOutSpawnEntityLiving.class, "a");
    private static final Field LIVING_TYPE = requireField(PacketPlayOutSpawnEntityLiving.class, "b");
    private static final Field LIVING_X = requireField(PacketPlayOutSpawnEntityLiving.class, "c");
    private static final Field LIVING_Y = requireField(PacketPlayOutSpawnEntityLiving.class, "d");
    private static final Field LIVING_Z = requireField(PacketPlayOutSpawnEntityLiving.class, "e");
    private static final Field LIVING_WATCHER = requireField(PacketPlayOutSpawnEntityLiving.class, "l");
    private static final AtomicInteger FALLBACK_HOLO_IDS = new AtomicInteger(1_650_000_000);

    private final MicetPvP plugin;
    private final EventManager eventManager;
    private final BiConsumer<Player, Packet> packetSender;

    private HolographicDisplaysBridge hdBridge;
    private PacketPlayerNpc activeNpc;
    private Object hdHologram;
    private final List<Object> hdLines = new ArrayList<>();
    private final List<Integer> fallbackHoloIds = new ArrayList<>();
    private List<String> lastRenderedLines = Collections.emptyList();

    private final Set<UUID> visibleViewers = new HashSet<>();
    private final Map<UUID, Long> lastClickNanos = new ConcurrentHashMap<>();
    private final Map<UUID, Long> joinReadyAtNanos = new ConcurrentHashMap<>();
    private BukkitTask visibilityTask;
    private PacketListener useEntityListener;
    private boolean listenerRegistered;

    public TournamentNpcManager(MicetPvP plugin, EventManager eventManager) {
        this(plugin, eventManager, PacketPlayerNpc::sendPacket);
    }

    public TournamentNpcManager(MicetPvP plugin, EventManager eventManager,
                                BiConsumer<Player, Packet> packetSender) {
        this.plugin = plugin;
        this.eventManager = eventManager;
        this.packetSender = packetSender;
    }

    public void enable() {
        hdBridge = HolographicDisplaysBridge.hookIfPresent(plugin);
        reload();
    }

    public void reload() {
        despawnCurrent();
        EventConfig config = eventManager.getConfig();
        if (!config.isNpcEnabled() || config.getNpcLocation() == null) {
            unregisterHooks();
            return;
        }
        Location location = config.getNpcLocation();
        if (location.getWorld() == null) {
            unregisterHooks();
            return;
        }

        activeNpc = new PacketPlayerNpc(
                location,
                config.getNpcName(),
                config.getNpcHeldItem(),
                config.getNpcSkinTexture(),
                config.getNpcSkinSignature());

        registerHooks();
        refreshHologram();
        syncVisibilityForAll();
    }

    public void shutdown() {
        despawnCurrent();
        unregisterHooks();
        lastClickNanos.clear();
        joinReadyAtNanos.clear();
        hdBridge = null;
    }

    public void setNpcLocation(Location location) throws IOException {
        eventManager.getConfig().saveNpcLocation(location);
        reload();
    }

    public boolean removeNpc() throws IOException {
        if (eventManager.getConfig().getNpcLocation() == null && activeNpc == null) {
            return false;
        }
        eventManager.getConfig().saveNpcLocation(null);
        reload();
        return true;
    }

    public PacketPlayerNpc getActiveNpc() {
        return activeNpc;
    }

    public boolean isUsingHolographicDisplays() {
        return hdBridge != null && hdHologram != null;
    }

    public List<String> buildHologramLines() {
        List<String> lines = new ArrayList<>();
        lines.add(MenuText.text((Player) null, "event.npc-holo-title"));

        EventSession tournament = eventManager.getActivePublicTournament();
        if (tournament == null || !(tournament.getMode() instanceof TournamentMode)) {
            lines.add(MenuText.text((Player) null, "event.npc-holo-idle-1"));
            lines.add(MenuText.text((Player) null, "event.npc-holo-idle-2"));
            return lines;
        }

        TournamentMode mode = (TournamentMode) tournament.getMode();
        KitType kit = tournament.getOptions().resolveKitType();
        String kitName = kit != null ? kit.getDisplayName() : String.valueOf(tournament.getOptions().getKitId());
        int teamSize = tournament.getOptions().getTeamSize();

        switch (mode.getStage()) {
            case WAITING_FOR_TEAMS:
                lines.add(MenuText.text((Player) null, "event.npc-holo-recruiting-1", kitName, teamSize));
                lines.add(MenuText.text((Player) null, "event.npc-holo-recruiting-2",
                        mode.getActiveTeamCount(), tournament.getOptions().getRequiredTeams()));
                lines.add(MenuText.text((Player) null, "event.npc-holo-recruiting-3"));
                break;
            case COUNTDOWN:
                lines.add(MenuText.text((Player) null, "event.npc-holo-countdown-1", kitName, teamSize));
                lines.add(MenuText.text((Player) null, "event.npc-holo-countdown-2",
                        Math.max(0, mode.getCountdownSeconds()), mode.getActiveTeamCount()));
                lines.add(MenuText.text((Player) null, "event.npc-holo-countdown-3"));
                break;
            case IN_PROGRESS:
                lines.add(MenuText.text((Player) null, "event.npc-holo-running-1", kitName, teamSize));
                lines.add(MenuText.text((Player) null, "event.npc-holo-running-2",
                        mode.getCurrentRound(), mode.getActiveTeamCount()));
                lines.add(MenuText.text((Player) null, "event.npc-holo-running-3"));
                break;
            case CANCELLING:
                lines.add(MenuText.text((Player) null, "event.npc-holo-running-1", kitName, teamSize));
                lines.add(MenuText.text((Player) null, "event.npc-holo-cancelling"));
                break;
            default:
                lines.add(MenuText.text((Player) null, "event.npc-holo-idle-1"));
                lines.add(MenuText.text((Player) null, "event.npc-holo-idle-2"));
                break;
        }
        return lines;
    }

    public void refreshHologram() {
        if (activeNpc == null) {
            return;
        }
        List<String> lines = buildHologramLines();
        if (lines.equals(lastRenderedLines)) {
            return;
        }

        Location holoTop = activeNpc.getLocation().add(0.0D, eventManager.getConfig().getNpcHologramHeightOffset(), 0.0D);

        if (hdBridge != null) {
            updateHdHologram(holoTop, lines);
        } else {
            updateFallbackHologram(holoTop, lines);
        }
        lastRenderedLines = new ArrayList<>(lines);
    }

    private void updateHdHologram(Location top, List<String> lines) {
        try {
            if (hdHologram == null) {
                hdHologram = hdBridge.createHologram(plugin, top);
                hdLines.clear();
                for (String line : lines) {
                    hdLines.add(hdBridge.appendTextLine(hdHologram, line));
                }
                return;
            }
            if (hdLines.size() == lines.size()) {
                for (int i = 0; i < lines.size(); i++) {
                    if (i >= lastRenderedLines.size() || !lines.get(i).equals(lastRenderedLines.get(i))) {
                        hdBridge.setText(hdLines.get(i), lines.get(i));
                    }
                }
            } else {
                hdBridge.clearLines(hdHologram);
                hdLines.clear();
                for (String line : lines) {
                    hdLines.add(hdBridge.appendTextLine(hdHologram, line));
                }
            }
        } catch (ReflectiveOperationException ex) {
            if (plugin != null) {
                plugin.getLogger().warning("Tournament NPC hologram update failed: "
                        + HolographicDisplaysBridge.rootMessage(ex));
            }
        }
    }

    private void updateFallbackHologram(Location top, List<String> lines) {
        boolean countChanged = fallbackHoloIds.size() != lines.size();
        if (countChanged) {
            destroyFallbackForAll();
            fallbackHoloIds.clear();
            for (int i = 0; i < lines.size(); i++) {
                fallbackHoloIds.add(FALLBACK_HOLO_IDS.incrementAndGet());
            }
            for (UUID viewerId : visibleViewers) {
                Player viewer = Bukkit.getPlayer(viewerId);
                if (viewer != null && viewer.isOnline() && PacketPlayerNpc.isModernClient(viewer)) {
                    spawnFallbackLines(viewer, top, lines);
                }
            }
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            DataWatcher watcher = createArmorStandWatcher(lines.get(i));
            PacketPlayOutEntityMetadata meta = new PacketPlayOutEntityMetadata(fallbackHoloIds.get(i), watcher, true);
            for (UUID viewerId : visibleViewers) {
                Player viewer = Bukkit.getPlayer(viewerId);
                if (viewer != null && viewer.isOnline() && PacketPlayerNpc.isModernClient(viewer)) {
                    packetSender.accept(viewer, meta);
                }
            }
        }
    }

    private void spawnFallbackLines(Player viewer, Location top, List<String> lines) {
        for (int i = 0; i < lines.size() && i < fallbackHoloIds.size(); i++) {
            Location lineLoc = top.clone().add(0.0D, -(i * FALLBACK_LINE_SPACING) - 1.975D, 0.0D);
            packetSender.accept(viewer, buildFallbackArmorStandPacket(fallbackHoloIds.get(i), lineLoc, lines.get(i)));
        }
    }

    private void destroyFallbackFor(Player viewer) {
        if (fallbackHoloIds.isEmpty() || viewer == null) {
            return;
        }
        int[] ids = new int[fallbackHoloIds.size()];
        for (int i = 0; i < fallbackHoloIds.size(); i++) {
            ids[i] = fallbackHoloIds.get(i);
        }
        packetSender.accept(viewer, new PacketPlayOutEntityDestroy(ids));
    }

    private void destroyFallbackForAll() {
        for (UUID viewerId : visibleViewers) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null && viewer.isOnline()) {
                destroyFallbackFor(viewer);
            }
        }
    }

    public void handleNpcClick(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        long now = System.nanoTime();
        Long prev = lastClickNanos.put(player.getUniqueId(), now);
        if (prev != null && now - prev < CLICK_COOLDOWN_NANOS) {
            return;
        }

        EventSession tournament = eventManager.getActivePublicTournament();
        if (tournament != null && tournament.getMode() instanceof TournamentMode) {
            TournamentMode mode = (TournamentMode) tournament.getMode();
            if (mode.getStage() == TournamentMode.Stage.WAITING_FOR_TEAMS
                    || mode.isInInitialCountdown()) {
                eventManager.joinPublic(player, tournament);
                return;
            }
            if (mode.getStage() == TournamentMode.Stage.IN_PROGRESS
                    || mode.getStage() == TournamentMode.Stage.CANCELLING) {
                new TournamentLiveMatchesMenu(tournament).openMenu(player);
                return;
            }
        }

        if (!eventManager.getActivePublicSessions().isEmpty()) {
            new ActiveEventsMenu().openMenu(player);
        } else {
            MenuText.send(player, "event.no-active-tournament");
        }
    }

    private void syncVisibilityForAll() {
        if (activeNpc == null) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            syncVisibility(player);
        }
    }

    private void syncVisibility(Player player) {
        if (activeNpc == null || player == null || !player.isOnline()) {
            return;
        }
        UUID playerId = player.getUniqueId();
        Long readyAt = joinReadyAtNanos.get(playerId);
        if (readyAt != null) {
            if (System.nanoTime() < readyAt) {
                return;
            }
            joinReadyAtNanos.remove(playerId);
        }
        if (!PacketPlayerNpc.isReadyForPackets(player)) {
            return;
        }

        Location npcLoc = activeNpc.getLocation();
        Location playerLoc = player.getLocation();
        boolean sameWorld = npcLoc.getWorld() != null && npcLoc.getWorld().equals(playerLoc.getWorld());
        double distSq = sameWorld ? npcLoc.distanceSquared(playerLoc) : Double.MAX_VALUE;
        boolean currentlyVisible = visibleViewers.contains(playerId);

        if (!currentlyVisible && distSq <= SPAWN_RANGE_SQ) {
            visibleViewers.add(playerId);
            activeNpc.spawnFor(player, plugin, packetSender);
            if (hdBridge == null && !fallbackHoloIds.isEmpty() && PacketPlayerNpc.isModernClient(player)) {
                Location top = npcLoc.clone().add(0.0D, eventManager.getConfig().getNpcHologramHeightOffset(), 0.0D);
                spawnFallbackLines(player, top, lastRenderedLines);
            }
        } else if (currentlyVisible && distSq > DESPAWN_RANGE_SQ) {
            visibleViewers.remove(playerId);
            activeNpc.destroyFor(player, packetSender);
            destroyFallbackFor(player);
        }
    }

    private void despawnCurrent() {
        if (activeNpc != null) {
            for (UUID viewerId : new ArrayList<>(visibleViewers)) {
                Player viewer = Bukkit.getPlayer(viewerId);
                if (viewer != null && viewer.isOnline()) {
                    activeNpc.destroyFor(viewer, packetSender);
                    destroyFallbackFor(viewer);
                }
            }
        }
        visibleViewers.clear();
        activeNpc = null;
        lastRenderedLines = Collections.emptyList();
        fallbackHoloIds.clear();
        hdLines.clear();

        if (hdBridge != null && hdHologram != null) {
            try {
                hdBridge.deleteHologram(hdHologram);
            } catch (ReflectiveOperationException ignored) {
            }
            hdHologram = null;
        }
    }

    private void registerHooks() {
        if (plugin == null) {
            return;
        }
        if (!listenerRegistered) {
            Bukkit.getPluginManager().registerEvents(this, plugin);
            listenerRegistered = true;
        }
        if (visibilityTask == null) {
            visibilityTask = Bukkit.getScheduler().runTaskTimer(plugin, this::syncVisibilityForAll, 20L, 20L);
        }
        if (useEntityListener == null && Bukkit.getPluginManager().getPlugin("ProtocolLib") != null) {
            useEntityListener = new PacketAdapter(plugin, ListenerPriority.NORMAL, PacketType.Play.Client.USE_ENTITY) {
                @Override
                public void onPacketReceiving(PacketEvent event) {
                    PacketPlayerNpc npc = activeNpc;
                    if (npc == null) {
                        return;
                    }
                    Object handle = event.getPacket().getHandle();
                    if (!(handle instanceof PacketPlayInUseEntity)) {
                        return;
                    }
                    try {
                        int targetId = USE_ENTITY_ID.getInt(handle);
                        if (targetId != npc.getEntityId()) {
                            return;
                        }
                    } catch (IllegalAccessException ex) {
                        return;
                    }
                    event.setCancelled(true);
                    Player clicker = event.getPlayer();
                    if (clicker != null) {
                        Bukkit.getScheduler().runTask(plugin, () -> handleNpcClick(clicker));
                    }
                }
            };
            ProtocolLibrary.getProtocolManager().addPacketListener(useEntityListener);
        }
    }

    private void unregisterHooks() {
        if (visibilityTask != null) {
            visibilityTask.cancel();
            visibilityTask = null;
        }
        if (listenerRegistered) {
            HandlerList.unregisterAll(this);
            listenerRegistered = false;
        }
        if (useEntityListener != null) {
            try {
                ProtocolLibrary.getProtocolManager().removePacketListener(useEntityListener);
            } catch (RuntimeException | LinkageError ignored) {
            }
            useEntityListener = null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        visibleViewers.remove(id);
        joinReadyAtNanos.put(id, System.nanoTime() + JOIN_GRACE_NANOS);
        if (plugin != null && activeNpc != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> syncVisibility(event.getPlayer()), JOIN_SYNC_DELAY_TICKS);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        visibleViewers.remove(id);
        lastClickNanos.remove(id);
        joinReadyAtNanos.remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        visibleViewers.remove(event.getPlayer().getUniqueId());
        if (plugin != null && activeNpc != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> syncVisibility(event.getPlayer()), 5L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (plugin == null || activeNpc == null) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from == null || to == null) {
            return;
        }
        if (from.getWorld() != to.getWorld()) {
            visibleViewers.remove(event.getPlayer().getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin, () -> syncVisibility(event.getPlayer()), 5L);
        } else if (from.distanceSquared(to) > TELEPORT_RESYNC_DIST_SQ) {
            UUID playerId = event.getPlayer().getUniqueId();
            if (visibleViewers.remove(playerId)) {
                activeNpc.destroyFor(event.getPlayer(), packetSender);
                destroyFallbackFor(event.getPlayer());
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> syncVisibility(event.getPlayer()), 5L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        visibleViewers.remove(event.getPlayer().getUniqueId());
        if (plugin != null && activeNpc != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> syncVisibility(event.getPlayer()), 5L);
        }
    }

    private static PacketPlayOutSpawnEntityLiving buildFallbackArmorStandPacket(int id, Location loc, String text) {
        PacketPlayOutSpawnEntityLiving packet = new PacketPlayOutSpawnEntityLiving();
        try {
            LIVING_ID.setInt(packet, id);
            LIVING_TYPE.setInt(packet, ARMOR_STAND_TYPE_1_8);
            LIVING_X.setInt(packet, MathHelper.floor(loc.getX() * 32.0D));
            LIVING_Y.setInt(packet, MathHelper.floor(loc.getY() * 32.0D));
            LIVING_Z.setInt(packet, MathHelper.floor(loc.getZ() * 32.0D));
            LIVING_WATCHER.set(packet, createArmorStandWatcher(text));
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Failed to construct fallback hologram packet", ex);
        }
        return packet;
    }

    private static DataWatcher createArmorStandWatcher(String text) {
        DataWatcher watcher = new DataWatcher((net.minecraft.server.v1_7_R4.Entity) null);
        watcher.a(0, (byte) 0x20); // invisible
        watcher.a(2, clampFallbackLine(text)); // custom name
        watcher.a(3, (byte) 1); // custom name visible
        return watcher;
    }

    private static String clampFallbackLine(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        int end = Math.min(raw.length(), FALLBACK_MAX_LINE_LENGTH);
        while (end > 0 && raw.charAt(end - 1) == '\u00A7') {
            end--;
        }
        return raw.substring(0, end);
    }

    private static Field requireField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }
}
