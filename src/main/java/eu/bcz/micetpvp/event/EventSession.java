package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.util.VisibilityUtils;
import eu.revils.revilspvp.kt.util.ItemBuilder;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Runtime session representing one hosted Event or Tournament (Public or Party-private).
 * Strictly separates participants and spectators into disjoint UUID sets and owns all
 * scheduled tasks and arena lifecycle for idempotent cleanup.
 */
public final class EventSession {

    private final int id;
    private final UUID sessionUuid = UUID.randomUUID();
    private final EventManager manager;
    private final EventType type;
    private final EventScope scope;
    private final UUID hostUuid;
    private final String hostName;
    private final UUID partyId;
    private final EventOptions options;
    private final EventMode mode;

    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final Set<UUID> creativeSpectators = new HashSet<>();
    private final List<BukkitTask> trackedTasks = new ArrayList<>();

    private EventState state = EventState.QUEUED;
    private Arena arena;
    private boolean snapshotTaken;
    private long recruitingEndsAt;
    private long startedAt;
    private int recruitingBroadcastCounter;

    public EventSession(int id, EventManager manager, EventType type, EventScope scope,
                        UUID hostUuid, String hostName, UUID partyId, EventOptions options, EventMode mode) {
        this.id = id;
        this.manager = manager;
        this.type = type;
        this.scope = scope;
        this.hostUuid = hostUuid;
        this.hostName = hostName == null ? "Console" : hostName;
        this.partyId = partyId;
        this.options = options;
        this.mode = mode;
    }

    public int getId() {
        return id;
    }

    public UUID getSessionUuid() {
        return sessionUuid;
    }

    public EventManager getManager() {
        return manager;
    }

    public EventType getType() {
        return type;
    }

    public EventScope getScope() {
        return scope;
    }

    public UUID getHostUuid() {
        return hostUuid;
    }

    public String getHostName() {
        return hostName;
    }

    public UUID getPartyId() {
        return partyId;
    }

    public EventOptions getOptions() {
        return options;
    }

    public EventMode getMode() {
        return mode;
    }

    public EventState getState() {
        return state;
    }

    public void setState(EventState state) {
        this.state = state;
        manager.refreshNpcHologramIfRelevant(this);
    }

    public Arena getArena() {
        return arena;
    }

    public void setArena(Arena arena) {
        this.arena = arena;
    }

    public long getRecruitingEndsAt() {
        return recruitingEndsAt;
    }

    public void setRecruitingEndsAt(long recruitingEndsAt) {
        this.recruitingEndsAt = recruitingEndsAt;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public int incrementBroadcastCounter() {
        return ++recruitingBroadcastCounter;
    }

    public void resetBroadcastCounter() {
        recruitingBroadcastCounter = 0;
    }

    /**
     * True when players in this session physically occupy an allocated Event arena
     * (Sumo/Brackets/LMS/Skywars) and must NOT be treated as being in the main lobby.
     */
    public boolean isOccupyingArena() {
        return type.usesDedicatedArena() && state != EventState.QUEUED && state != EventState.ENDED;
    }

    public Set<UUID> getParticipants() {
        return Collections.unmodifiableSet(participants);
    }

    public Set<UUID> getSpectators() {
        return Collections.unmodifiableSet(spectators);
    }

    public boolean isParticipant(UUID uuid) {
        return uuid != null && participants.contains(uuid);
    }

    public boolean isSpectator(UUID uuid) {
        return uuid != null && spectators.contains(uuid);
    }

    public boolean isCreativeSpectator(UUID uuid) {
        return uuid != null && creativeSpectators.contains(uuid);
    }

    public boolean isMemberOrSpectator(UUID uuid) {
        return uuid != null && (participants.contains(uuid) || spectators.contains(uuid));
    }

    public Set<UUID> getAllMembers() {
        Set<UUID> all = new LinkedHashSet<>(participants);
        all.addAll(spectators);
        return Collections.unmodifiableSet(all);
    }

    public List<Player> getOnlineParticipants() {
        return resolveOnline(participants);
    }

    public List<Player> getOnlineSpectators() {
        return resolveOnline(spectators);
    }

    public List<Player> getAllOnlinePlayers() {
        return resolveOnline(getAllMembers());
    }

    public int getOnlineParticipantCount() {
        int count = 0;
        for (UUID uuid : participants) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                count++;
            }
        }
        return count;
    }

    public int getMaxPlayers() {
        return mode.getMaxPlayers(this);
    }

    public void trackTask(BukkitTask task) {
        if (task != null) {
            trackedTasks.add(task);
        }
    }

    public void cancelAllTasks() {
        for (BukkitTask task : trackedTasks) {
            if (task != null) {
                task.cancel();
            }
        }
        trackedTasks.clear();
    }

    public void registerParticipantInternal(UUID uuid) {
        if (uuid == null || state == EventState.ENDED) {
            return;
        }
        spectators.remove(uuid);
        creativeSpectators.remove(uuid);
        participants.add(uuid);
        manager.indexPlayer(uuid, this);
    }

    public void registerSpectatorInternal(UUID uuid, boolean creative) {
        if (uuid == null || state == EventState.ENDED) {
            return;
        }
        participants.remove(uuid);
        spectators.add(uuid);
        if (creative) {
            creativeSpectators.add(uuid);
        } else {
            creativeSpectators.remove(uuid);
        }
        manager.indexPlayer(uuid, this);
    }

    public void unregisterPlayerInternal(UUID uuid) {
        if (uuid == null) {
            return;
        }
        participants.remove(uuid);
        spectators.remove(uuid);
        creativeSpectators.remove(uuid);
        manager.unindexPlayer(uuid, this);
    }

    public void addParticipant(Player player) {
        if (player == null || state == EventState.ENDED) {
            return;
        }
        UUID uuid = player.getUniqueId();
        spectators.remove(uuid);
        creativeSpectators.remove(uuid);
        participants.add(uuid);
        manager.indexPlayer(uuid, this);

        if (type.usesDedicatedArena()) {
            resetToEventLobby(player);
            int max = getMaxPlayers();
            String countText = max > 0 ? (participants.size() + "/" + max) : String.valueOf(participants.size());
            sendLocalized("event.player-joined", player.getName(), countText);
        }

        mode.onParticipantJoin(this, player);
        refreshVisualsFor(player);
        refreshAllVisibility();
    }

    public void addSpectator(Player player, boolean creative) {
        if (player == null || state == EventState.ENDED) {
            return;
        }
        UUID uuid = player.getUniqueId();
        boolean wasParticipant = participants.remove(uuid);
        spectators.add(uuid);
        if (creative) {
            creativeSpectators.add(uuid);
        } else {
            creativeSpectators.remove(uuid);
        }
        manager.indexPlayer(uuid, this);

        if (type.usesDedicatedArena()) {
            resetToSpectator(player);
            Location target = resolveSpectatorLocation();
            if (target != null) {
                player.teleport(target);
            }
            if (!wasParticipant) {
                sendLocalized("event.player-spectating", player.getName());
            }
        }

        mode.onSpectatorJoin(this, player);
        refreshVisualsFor(player);
        refreshAllVisibility();
    }

    public void moveToSpectator(Player player, boolean creative) {
        addSpectator(player, creative);
    }

    public void removePlayer(UUID uuid, boolean disconnected, boolean returnToLobby) {
        if (uuid == null) {
            return;
        }
        boolean wasParticipant = participants.remove(uuid);
        boolean wasSpectator = spectators.remove(uuid);
        creativeSpectators.remove(uuid);
        manager.unindexPlayer(uuid, this);

        if (!wasParticipant && !wasSpectator) {
            return;
        }

        if (wasParticipant) {
            mode.onParticipantLeave(this, uuid, disconnected);
        } else {
            mode.onSpectatorLeave(this, uuid);
        }

        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
            if (returnToLobby && type.usesDedicatedArena()) {
                returnPlayerToLobby(player);
            } else {
                refreshVisualsFor(player);
            }
        }
        refreshAllVisibility();
        manager.refreshNpcHologramIfRelevant(this);
    }

    public void startGameplay() {
        if (state == EventState.ENDED) {
            return;
        }
        if (!mode.canStart(this)) {
            sendLocalized("event.not-enough-players", type.getId());
            end();
            return;
        }
        if (type.usesDedicatedArena() && arena != null) {
            arena.takeSnapshot();
            snapshotTaken = true;
        }
        startedAt = System.currentTimeMillis();
        setState(EventState.RUNNING);
        mode.onStart(this);
        refreshAllVisuals();
    }

    public void end() {
        if (state == EventState.ENDED) {
            return;
        }
        state = EventState.ENDED;
        cancelAllTasks();

        try {
            mode.onEnd(this);
        } catch (RuntimeException ex) {
            manager.logWarning("Error in mode.onEnd for session #" + id + ": " + ex.getMessage());
        }

        Set<UUID> allMembers = new LinkedHashSet<>(participants);
        allMembers.addAll(spectators);
        participants.clear();
        spectators.clear();
        creativeSpectators.clear();

        for (UUID uuid : allMembers) {
            manager.unindexPlayer(uuid, this);
        }

        restoreAndReleaseArena();

        if (type.usesDedicatedArena()) {
            for (UUID uuid : allMembers) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()) {
                    returnPlayerToLobby(player);
                }
            }
        } else {
            for (UUID uuid : allMembers) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()) {
                    refreshVisualsFor(player);
                }
            }
        }

        manager.onSessionEnded(this);
    }

    public void restoreAndReleaseArena() {
        Arena allocated = this.arena;
        this.arena = null;
        if (allocated == null) {
            snapshotTaken = false;
            return;
        }
        if (snapshotTaken) {
            snapshotTaken = false;
            try {
                allocated.restore();
            } catch (RuntimeException ex) {
                manager.logWarning("Failed to restore arena snapshot for event #" + id + ": " + ex.getMessage());
            }
        }
        manager.releaseEventArena(allocated);
    }

    public void resetToEventLobby(Player player) {
        if (player == null) {
            return;
        }
        if (spectators.contains(player.getUniqueId())) {
            resetToSpectator(player);
            return;
        }
        Location lobbySpawn = resolveEventLobbyLocation();
        if (lobbySpawn != null) {
            player.teleport(lobbySpawn);
        }
        clearPlayerState(player, GameMode.SURVIVAL, false);
        player.getInventory().setItem(8, createLeaveItem(player));
        player.updateInventory();
    }

    public void resetToSpectator(Player player) {
        if (player == null) {
            return;
        }
        GameMode modeToUse = creativeSpectators.contains(player.getUniqueId()) ? GameMode.CREATIVE : GameMode.SURVIVAL;
        clearPlayerState(player, modeToUse, true);
        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 0));
        player.getInventory().setItem(8, createLeaveItem(player));
        player.updateInventory();
    }

    private void clearPlayerState(Player player, GameMode gameMode, boolean allowFlight) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setHeldItemSlot(0);
        player.setGameMode(gameMode);
        player.setAllowFlight(allowFlight);
        player.setFlying(allowFlight);
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.setSaturation(20F);
        player.setFireTicks(0);
        player.setFallDistance(0F);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
    }

    public Location resolveEventLobbyLocation() {
        if (arena == null) {
            return null;
        }
        if (arena.getSpectatorSpawn() != null) {
            return arena.getSpectatorSpawn().clone().add(0.0D, -1.0D, 0.0D);
        }
        return arena.getTeam1Spawn() != null ? arena.getTeam1Spawn().clone() : null;
    }

    public Location resolveSpectatorLocation() {
        if (arena == null) {
            return null;
        }
        if (type == EventType.LMS || type == EventType.SKYWARS) {
            if (arena.getTeam1Spawn() != null) {
                return arena.getTeam1Spawn().clone();
            }
        }
        if (arena.getSpectatorSpawn() != null) {
            return arena.getSpectatorSpawn().clone();
        }
        return arena.getTeam1Spawn() != null ? arena.getTeam1Spawn().clone() : null;
    }

    public Location[] getFirstSpawnLocations() {
        return computeSpawnLocations(arena == null ? null : arena.getTeam1Spawn());
    }

    public Location[] getSecondSpawnLocations() {
        return computeSpawnLocations(arena == null ? null : arena.getTeam2Spawn());
    }

    private Location[] computeSpawnLocations(Location base) {
        if (base == null) {
            return new Location[0];
        }
        if (options.isDuos()) {
            Vector dir = base.getDirection();
            Location left = base.clone().add(new Vector(-dir.getZ(), 0.0D, dir.getX()));
            Location right = base.clone().add(new Vector(dir.getZ(), 0.0D, -dir.getX()));
            return new Location[] { left, right };
        }
        return new Location[] { base.clone() };
    }

    public static ItemStack createLeaveItem(Player viewer) {
        return ItemBuilder.of(Material.INK_SACK)
                .data((short) 1)
                .name(MenuText.text(viewer, "event.leave-item-name"))
                .build();
    }

    public static boolean isLeaveItem(ItemStack item) {
        if (item == null || item.getType() != Material.INK_SACK || item.getDurability() != 1) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return false;
        }
        String name = meta.getDisplayName();
        return name.equals(MenuText.text((Player) null, "event.leave-item-name"))
                || name.contains("Leave Event")
                || name.contains("离开活动");
    }

    public void sendLocalized(String key, Object... args) {
        for (Player player : getAllOnlinePlayers()) {
            MenuText.send(player, key, args);
        }
    }

    public void sendRaw(String message) {
        for (Player player : getAllOnlinePlayers()) {
            player.sendMessage(message);
        }
    }

    public void refreshVisualsFor(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        try {
            FrozenNametagHandler.reloadPlayer(player);
            FrozenNametagHandler.reloadOthersFor(player);
        } catch (RuntimeException ignored) {
            // Safe in unit tests where qLib is not initialized.
        }
        try {
            VisibilityUtils.updateVisibility(player);
        } catch (RuntimeException ignored) {
        }
    }

    public void refreshAllVisuals() {
        for (Player player : getAllOnlinePlayers()) {
            refreshVisualsFor(player);
        }
    }

    public void refreshAllVisibility() {
        for (Player player : getAllOnlinePlayers()) {
            try {
                VisibilityUtils.updateVisibility(player);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void returnPlayerToLobby(Player player) {
        MicetPvP plugin = manager.getPlugin();
        if (plugin != null && plugin.getLobbyHandler() != null) {
            plugin.getLobbyHandler().returnToLobby(player);
        }
        refreshVisualsFor(player);
    }

    private List<Player> resolveOnline(Collection<UUID> uuids) {
        List<Player> list = new ArrayList<>();
        for (UUID uuid : uuids) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                list.add(player);
            }
        }
        return list;
    }
}
