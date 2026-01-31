package eu.revils.revilspvp.Micet.misplace;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.event.MatchStartEvent;
import eu.revils.revilspvp.match.event.MatchTerminateEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class MisplaceManager implements Listener {

    private final JavaPlugin plugin;
    public boolean isEnabled = true;

    private static final long ATTACK_WINDOW_MS = 2000;
    private static final long DAMAGE_WINDOW_MS = 500;

    private final Map<UUID, Double> playerKitDelayCache = new ConcurrentHashMap<>();

    private final Map<UUID, Long> lastAttackTime = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastDamageTime = new ConcurrentHashMap<>();

    private final Map<UUID, Double> currentDelayMap = new ConcurrentHashMap<>();
    private final Map<String, Double> kitDelaySettings = new HashMap<>();

    private final ScheduledExecutorService packetScheduler = Executors.newScheduledThreadPool(4);

    private static final List<PacketType> MOVE_PACKETS = Arrays.asList(
            PacketType.Play.Server.REL_ENTITY_MOVE,
            PacketType.Play.Server.ENTITY_MOVE_LOOK,
            PacketType.Play.Server.ENTITY_TELEPORT,
            PacketType.Play.Server.ENTITY_LOOK);

    public MisplaceManager(JavaPlugin plugin) {
        this.plugin = plugin;
        setupKitSettings();

        // Register protocol listener
        ProtocolLibrary.getProtocolManager()
                .addPacketListener(new PacketAdapter(plugin, ListenerPriority.HIGHEST, MOVE_PACKETS) {
                    @Override
                    public void onPacketSending(PacketEvent event) {
                        if (!isEnabled)
                            return;
                        handleMovePacket(event);
                    }
                });

        // Async cleanup task
        new BukkitRunnable() {
            @Override
            public void run() {
                long now = System.currentTimeMillis();
                lastAttackTime.values().removeIf(t -> now - t > 10000);
                lastDamageTime.values().removeIf(t -> now - t > 10000);

                Iterator<UUID> cacheIt = playerKitDelayCache.keySet().iterator();
                while (cacheIt.hasNext()) {
                    UUID uuid = cacheIt.next();
                    if (Bukkit.getPlayer(uuid) == null) {
                        cacheIt.remove();
                        currentDelayMap.remove(uuid);
                    }
                }
            }
        }.runTaskTimerAsynchronously(plugin, 1200L, 1200L);

        // Sync check task (5s)
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!isEnabled)
                    return;
                for (World world : Bukkit.getWorlds()) {
                    for (Player player : world.getPlayers()) {
                        UUID uuid = player.getUniqueId();
                        if (playerKitDelayCache.containsKey(uuid))
                            continue;

                        Match match = RevilsPvP.getInstance().getMatchHandler().getMatchPlaying(player);
                        if (match != null) {
                            updatePlayerCache(player, match.getKitType());
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 100L, 100L);
    }

    public void onDisable() {
        packetScheduler.shutdownNow();
    }

    private void setupKitSettings() {
        kitDelaySettings.put("nodebuff", 1.4); // 70ms
        kitDelaySettings.put("boxing", 2.3); // 115ms
        kitDelaySettings.put("builduhc", 0.0);
        kitDelaySettings.put("sumo", 0.0);
        kitDelaySettings.put("combo", 0.0);
        kitDelaySettings.put("gapple", 1.4);
        kitDelaySettings.put("diamond", 0.0);
        kitDelaySettings.put("enderpot", 1.4);
        kitDelaySettings.put("debuff", 0.0);
        // Add more mappings if kit IDs differ in RevilsPvP
        kitDelaySettings.put("bestbcz", 1.4); // Assuming team fight is similar to nodebuff
    }

    public double getPlayerDelay(Player player) {
        return playerKitDelayCache.getOrDefault(player.getUniqueId(), 0.0);
    }

    // Event Listeners

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchStart(MatchStartEvent event) {
        Match match = event.getMatch();
        KitType kitType = match.getKitType();
        for (UUID uuid : event.getMatch().getAllPlayers()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                updatePlayerCache(player, kitType);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchTerminate(MatchTerminateEvent event) {
        for (UUID uuid : event.getMatch().getAllPlayers()) {
            Player player = Bukkit.getPlayer(uuid);
            clearPlayerCache(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clearPlayerCache(event.getPlayer());
    }

    private void clearPlayerCache(Player player) {
        if (player != null) {
            playerKitDelayCache.remove(player.getUniqueId());
        }
    }

    private void updatePlayerCache(Player player, KitType kitType) {
        if (kitType == null) {
            playerKitDelayCache.remove(player.getUniqueId());
            return;
        }

        // Check if ranked support implies strict settings (original had isElo check)
        // For now using kit name mapping
        String kitName = kitType.getId().toLowerCase();
        double delay = kitDelaySettings.getOrDefault(kitName, 0.0); // Default 0.0 if not mapped to avoid accidental lag

        playerKitDelayCache.put(player.getUniqueId(), delay);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            lastAttackTime.put(event.getDamager().getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            lastDamageTime.put(event.getEntity().getUniqueId(), System.currentTimeMillis());
        }
    }

    // Packet Handling

    private void handleMovePacket(PacketEvent event) {
        final Player receiver = event.getPlayer();
        int entityId = event.getPacket().getIntegers().read(0);

        Entity movingEntity = null;
        try {
            movingEntity = ProtocolLibrary.getProtocolManager().getEntityFromID(receiver.getWorld(), entityId);
        } catch (Exception e) {
            for (Entity ent : receiver.getWorld().getEntities()) {
                if (ent.getEntityId() == entityId) {
                    movingEntity = ent;
                    break;
                }
            }
        }

        if (movingEntity instanceof Player && movingEntity.getEntityId() != receiver.getEntityId()) {
            Player attacker = (Player) movingEntity;
            UUID attackerUUID = attacker.getUniqueId();

            double maxDelayForThisKit = playerKitDelayCache.getOrDefault(attackerUUID, 0.0);
            double targetDelay = isInComboState(attacker) ? maxDelayForThisKit : 0.0;

            double currentDelay = currentDelayMap.getOrDefault(attackerUUID, 0.0);
            double step = 0.25;

            if (currentDelay < targetDelay) {
                currentDelay = Math.min(currentDelay + step, targetDelay);
            } else if (currentDelay > targetDelay) {
                currentDelay = Math.max(currentDelay - step, targetDelay);
            }
            currentDelayMap.put(attackerUUID, currentDelay);

            if (currentDelay > 0.05) {
                if (!event.isCancelled()) {
                    event.setCancelled(true);
                    final PacketContainer packet = event.getPacket().deepClone();

                    long delayMs = (long) (currentDelay * 50.0);

                    packetScheduler.schedule(() -> {
                        try {
                            ProtocolLibrary.getProtocolManager().sendServerPacket(receiver, packet, false);
                        } catch (InvocationTargetException e) {
                            plugin.getLogger().log(Level.WARNING, "Error sending misplaced packet", e);
                        }
                    }, delayMs, TimeUnit.MILLISECONDS);
                }
            }
        }
    }

    private boolean isInComboState(Player player) {
        long now = System.currentTimeMillis();
        UUID uid = player.getUniqueId();

        Long lastAttack = lastAttackTime.get(uid);
        if (lastAttack == null || (now - lastAttack > ATTACK_WINDOW_MS)) {
            return false;
        }

        Long lastDamage = lastDamageTime.get(uid);
        if (lastDamage != null && (now - lastDamage <= DAMAGE_WINDOW_MS)) {
            return false;
        }

        return true;
    }
}
