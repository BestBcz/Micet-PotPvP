package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import net.minecraft.server.v1_8_R3.MathHelper;
import net.minecraft.server.v1_8_R3.MinecraftServer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** MicetSpigot handles use before the movement packet carrying that frame's aim. */
public final class FireballLookSync extends PacketListenerAbstract implements Listener {
    private final Map<Player, Consumer<Look>> pending = new IdentityHashMap<>();

    private final Map<UUID, Look> lastLook = new ConcurrentHashMap<>();
    private final Set<UUID> awaitingMovement = ConcurrentHashMap.newKeySet();

    record Look(boolean rotated, float yaw, float pitch) {}

    public FireballLookSync() {
        super(PacketListenerPriority.MONITOR);
    }

    public static FireballLookSync register(MicetPvP plugin) {
        FireballLookSync sync = new FireballLookSync();
        Bukkit.getPluginManager().registerEvents(sync, plugin);
        PacketEvents.getAPI().getEventManager().registerListener(sync);
        return sync;
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() == MicetPvP.getInstance()) {
            PacketEvents.getAPI().getEventManager().unregisterListener(this);
            lastLook.clear();
            awaitingMovement.clear();
            pending.clear();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        cancel(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlotChange(PlayerItemHeldEvent event) {
        if (event.getPreviousSlot() != event.getNewSlot()) {
            cancel(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        lastLook.remove(id);
        awaitingMovement.remove(id);
        cancel(event.getPlayer());
    }

    public void requestLaunch(Match match, Player player, Map<UUID, Long> cooldowns) {
        if (match.getState() != MatchState.IN_PROGRESS || match.isRespawning(player)) {
            player.updateInventory();
            return;
        }
        int cooldown = ModeConfig.fireballCooldownTicks();
        if (ExplosiveCombatHelper.isOnFireballCooldown(cooldowns, player.getUniqueId(),
                cooldown, System.currentTimeMillis())) {
            return;
        }
        queue(player, eye -> {
            if (match.getState() == MatchState.IN_PROGRESS && !match.isRespawning(player)
                    && MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player) == match) {
                ExplosiveCombatHelper.launchFireball(match, player, cooldowns,
                        cooldown, ExplosiveCombatHelper.ExplosiveProfile.fireball(), eye);
            }
        });
    }

    void queue(Player player, Consumer<Location> launch) {
        ItemStack hand = player.getItemInHand();
        if (pending.containsKey(player) || hand == null || hand.getType() != Material.FIREBALL) {
            return;
        }

        Location eye = player.getEyeLocation();
        int slot = player.getInventory().getHeldItemSlot();
        ItemStack item = hand.clone();
        Consumer<Look> shot = movement -> {
            if (!player.isOnline() || player.isDead() || player.getWorld() != eye.getWorld()
                    || player.getInventory().getHeldItemSlot() != slot || !item.equals(player.getItemInHand())) {
                return;
            }
            // Keep the click origin even when the next packet also changes position.
            launch.accept(aim(eye, movement == null ? lastLook.get(player.getUniqueId()) : movement));
        };
        pending.put(player, shot);

        // MicetSpigot drains packets BEFORE the scheduler. Delay 1 runs this same tick,
        // delay 2 gives the next network pass a chance to deliver the matching look.
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (pending.remove(player, shot)) {
                shot.accept(null);
            }
        }, 2L);
    }

    private static Location aim(Location eye, Look movement) {
        float yaw = eye.getYaw();
        float pitch = eye.getPitch();
        if (movement != null && movement.rotated && Float.isFinite(movement.yaw) && Float.isFinite(movement.pitch)) {
            yaw = movement.yaw;
            pitch = movement.pitch;
        }
        Location aim = eye.clone();
        aim.setYaw(MathHelper.g(yaw));
        aim.setPitch(Math.max(-90.0F, Math.min(90.0F, pitch)));
        return aim;
    }

    void cancel(Player player) {
        pending.remove(player);
    }

    @Override public void onPacketReceive(PacketReceiveEvent event) {
        if (event.isCancelled()) return;
        Player player = event.getPlayer();
        UUID id = event.getUser().getUUID();
        if (player == null || id == null) return;
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            // Use and flying can both arrive before Bukkit processes the use.
            awaitingMovement.add(id);
        } else if (WrapperPlayClientPlayerFlying.isFlying(event.getPacketType())) {
            var movement = new WrapperPlayClientPlayerFlying(event);
            var pos = movement.getLocation();
            Look look = new Look(movement.hasRotationChanged(), pos.getYaw(), pos.getPitch());
            remember(id, look);
            if (awaitingMovement.remove(id)) {
                // FIFO with the preceding vanilla use, before the scheduler heartbeat.
                MinecraftServer.getServer().postToMainThread(() -> onMovement(player, look));
            }
        }
    }

    void remember(UUID id, Look look) {
        if (look.rotated && Float.isFinite(look.yaw) && Float.isFinite(look.pitch)) lastLook.put(id, look);
    }

    void onMovement(Player player, Look look) {
        Consumer<Look> shot = pending.remove(player);
        if (shot != null) shot.accept(look);
    }
}
