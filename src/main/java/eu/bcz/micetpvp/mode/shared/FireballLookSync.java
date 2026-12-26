package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import net.hylist.HylistSpigot;
import net.hylist.handler.PacketHandler;
import net.minecraft.server.v1_7_R4.MathHelper;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayInFlying;
import net.minecraft.server.v1_7_R4.PlayerConnection;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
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
import java.util.function.Consumer;

/** MicetSpigot handles use before the movement packet carrying that frame's aim. */
public final class FireballLookSync implements PacketHandler, Listener {
    private final Map<Player, Consumer<PacketPlayInFlying>> pending = new IdentityHashMap<>();

    public static FireballLookSync register(MicetPvP plugin) {
        FireballLookSync sync = new FireballLookSync();
        Bukkit.getPluginManager().registerEvents(sync, plugin);
        HylistSpigot.INSTANCE.addPacketHandler(sync);
        return sync;
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() == MicetPvP.getInstance()) {
            HylistSpigot.INSTANCE.getPacketHandlers().remove(this);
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
        PlayerConnection connection = ((CraftPlayer) player).getHandle().playerConnection;
        Consumer<PacketPlayInFlying> shot = movement -> {
            if (!player.isOnline() || player.isDead() || player.getWorld() != eye.getWorld()
                    || player.getInventory().getHeldItemSlot() != slot || !item.equals(player.getItemInHand())) {
                return;
            }
            // The packet hook runs after movement. Keep the click's origin, just as a rod cast does.
            launch.accept(aim(eye, movement, connection.lastClientYaw, connection.lastClientPitch));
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

    private static Location aim(Location eye, PacketPlayInFlying movement, float lastYaw, float lastPitch) {
        float yaw = eye.getYaw();
        float pitch = eye.getPitch();
        if (movement == null) {
            if (Float.isFinite(lastYaw)) yaw = lastYaw;
            if (Float.isFinite(lastPitch)) pitch = lastPitch;
        } else if (movement.k() && Float.isFinite(movement.g()) && Float.isFinite(movement.h())) {
            yaw = movement.g();
            pitch = movement.h();
        }
        Location aim = eye.clone();
        aim.setYaw(MathHelper.g(yaw));
        aim.setPitch(Math.max(-90.0F, Math.min(90.0F, pitch)));
        return aim;
    }

    void cancel(Player player) {
        pending.remove(player);
    }

    @Override
    public void handleReceivedPacket(PlayerConnection connection, Packet packet) {
        // NetworkManager dispatches all four flying variants on the server thread.
        if (packet instanceof PacketPlayInFlying && !pending.isEmpty()) {
            Consumer<PacketPlayInFlying> shot = pending.remove(connection.getPlayer());
            if (shot != null) {
                shot.accept((PacketPlayInFlying) packet);
            }
        }
    }

    @Override
    public void handleSentPacket(PlayerConnection connection, Packet packet) {
    }
}
