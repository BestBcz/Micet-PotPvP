package eu.bcz.micetpvp.freeze;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import eu.bcz.micetpvp.MicetPvP;
import net.minecraft.server.v1_7_R4.DamageSource;
import net.minecraft.server.v1_7_R4.EntityBat;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.EntityTypes;
import net.minecraft.server.v1_7_R4.NBTTagCompound;
import net.minecraft.server.v1_7_R4.PacketPlayOutAttachEntity;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityMetadata;
import net.minecraft.server.v1_7_R4.PacketPlayOutSpawnEntityLiving;
import net.minecraft.server.v1_7_R4.PacketPlayInSteerVehicle;
import net.minecraft.server.v1_7_R4.WorldServer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freezes players without teleporting them by mounting them on an invisible,
 * immobile bat which cannot collide, run AI, or take damage.
 */
public final class PlayerFreezeHandler implements Listener {

    private static final double RIDING_VIEW_HEIGHT_COMPENSATION = 0.75D;

    private final MicetPvP plugin;
    private final Map<UUID, FreezeSession> frozenPlayers = new ConcurrentHashMap<>();
    private final Field attachedEntityIdField;
    private final Field attachedVehicleIdField;

    public PlayerFreezeHandler(MicetPvP plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        registerFrozenMountEntityType();
        try {
            attachedEntityIdField = PacketPlayOutAttachEntity.class.getDeclaredField("b");
            attachedVehicleIdField = PacketPlayOutAttachEntity.class.getDeclaredField("c");
            attachedEntityIdField.setAccessible(true);
            attachedVehicleIdField.setAccessible(true);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to access the 1.7.10 attach-entity packet", exception);
        }
        registerMountPacketGuards();
    }

    /**
     * Prevents server-side detach packets from removing a freeze, and restores
     * the client-only mount only when the player actually presses the dismount
     * key. Repeating attach packets every tick interferes with the 1.7.10
     * inventory screen after a window click, so mounting is event-driven.
     */
    private void registerMountPacketGuards() {
        ProtocolLibrary.getProtocolManager().addPacketListener(new PacketAdapter(
                plugin,
                ListenerPriority.HIGHEST,
                PacketType.Play.Server.ATTACH_ENTITY,
                PacketType.Play.Client.STEER_VEHICLE,
                PacketType.Play.Client.CLIENT_COMMAND,
                PacketType.Play.Client.CLOSE_WINDOW,
                PacketType.Play.Client.FLYING,
                PacketType.Play.Client.POSITION,
                PacketType.Play.Client.POSITION_LOOK) {
            @Override
            public void onPacketSending(PacketEvent event) {
                FreezeSession session = frozenPlayers.get(event.getPlayer().getUniqueId());
                if (session == null || session.mount == null) {
                    return;
                }

                PacketPlayOutAttachEntity packet =
                        (PacketPlayOutAttachEntity) event.getPacket().getHandle();
                try {
                    int attachedEntityId = attachedEntityIdField.getInt(packet);
                    int vehicleEntityId = attachedVehicleIdField.getInt(packet);
                    if (attachedEntityId == event.getPlayer().getEntityId()
                            && vehicleEntityId != session.mount.getId()
                            && !session.inventoryDetached) {
                        event.setCancelled(true);
                    }
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException("Unable to inspect attach-entity packet", exception);
                }
            }

            @Override
            public void onPacketReceiving(PacketEvent event) {
                if (event.getPacketType() == PacketType.Play.Client.CLIENT_COMMAND) {
                    if (event.getPacket().getClientCommands().size() > 0
                            && event.getPacket().getClientCommands().read(0)
                            == EnumWrappers.ClientCommand.OPEN_INVENTORY_ACHIEVEMENT) {
                        FreezeSession session = frozenPlayers.get(event.getPlayer().getUniqueId());
                        if (session != null && session.mount != null) {
                            session.inventoryDetached = true;
                            Player player = event.getPlayer();
                            Bukkit.getScheduler().runTask(plugin,
                                    () -> detachForInventory(player, session));
                        }
                    }
                    return;
                }

                if (event.getPacketType() == PacketType.Play.Client.CLOSE_WINDOW) {
                    Player player = event.getPlayer();
                    Bukkit.getScheduler().runTask(plugin, () -> reattachAfterInventory(player));
                    return;
                }

                if (event.getPacketType() == PacketType.Play.Client.FLYING
                        || event.getPacketType() == PacketType.Play.Client.POSITION
                        || event.getPacketType() == PacketType.Play.Client.POSITION_LOOK) {
                    FreezeSession session = frozenPlayers.get(event.getPlayer().getUniqueId());
                    if (session != null && session.inventoryDetached) {
                        event.setCancelled(true);
                    }
                    return;
                }

                PacketPlayInSteerVehicle packet =
                        (PacketPlayInSteerVehicle) event.getPacket().getHandle();
                if (!packet.f()) {
                    return;
                }

                Player player = event.getPlayer();
                Bukkit.getScheduler().runTask(plugin, () -> reattachIfFrozen(player));
            }
        });
    }

    /**
     * Spawn packets resolve living entity IDs by their exact NMS class. Only
     * add the custom class-to-ID entry; replacing the normal ID-to-class entry
     * would affect ordinary bats loaded by the server.
     */
    @SuppressWarnings("unchecked")
    private void registerFrozenMountEntityType() {
        try {
            Field classToIdField = EntityTypes.class.getDeclaredField("f");
            classToIdField.setAccessible(true);
            Map<Class<?>, Integer> classToId = (Map<Class<?>, Integer>) classToIdField.get(null);
            classToId.put(FrozenMount.class, 65); // Bat entity type in 1.7.10
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to register the frozen mount entity type", exception);
        }
    }

    /**
     * Freezes a player at their current position.
     *
     * @return true if the player is frozen (including when already frozen)
     */
    public boolean freeze(Player player) {
        requirePrimaryThread();
        Objects.requireNonNull(player, "player");

        if (frozenPlayers.containsKey(player.getUniqueId())) {
            return true;
        }

        if (!canMount(player)) {
            plugin.getLogger().warning("Cannot freeze " + player.getName()
                    + ": offline, dead, or already inside a server-side vehicle.");
            return false;
        }

        FreezeSession session = new FreezeSession();
        frozenPlayers.put(player.getUniqueId(), session);

        if (!mount(player, session)) {
            frozenPlayers.remove(player.getUniqueId(), session);
            return false;
        }

        return true;
    }

    /**
     * Removes a freeze created by this handler without teleporting the player.
     *
     * @return true if a freeze was removed
     */
    public boolean unfreeze(Player player) {
        requirePrimaryThread();
        Objects.requireNonNull(player, "player");

        FreezeSession session = frozenPlayers.remove(player.getUniqueId());
        if (session == null) {
            return false;
        }

        session.generation++;
        destroyVirtualMount(player, session, true);
        return true;
    }

    public boolean isFrozen(Player player) {
        requirePrimaryThread();
        Objects.requireNonNull(player, "player");
        return frozenPlayers.containsKey(player.getUniqueId());
    }

    public void unfreezeAll() {
        requirePrimaryThread();

        for (UUID playerUuid : new ArrayList<>(frozenPlayers.keySet())) {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player == null) {
                frozenPlayers.remove(playerUuid);
            } else {
                unfreeze(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        FreezeSession session = frozenPlayers.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        destroyVirtualMount(player, session, true);
        session.inventoryDetached = false;
        int generation = ++session.generation;

        Bukkit.getScheduler().runTask(plugin, () -> {
            FreezeSession current = frozenPlayers.get(player.getUniqueId());
            if (current != session || session.generation != generation) {
                return;
            }

            if (!canMount(player) || !mount(player, session)) {
                frozenPlayers.remove(player.getUniqueId(), session);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        unfreeze(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        FreezeSession session = frozenPlayers.remove(event.getPlayer().getUniqueId());
        if (session != null) {
            session.generation++;
            destroyMount(event.getPlayer(), session, false);
        }
    }

    private boolean mount(Player player, FreezeSession session) {
        FrozenMount mount = null;

        try {
            CraftPlayer craftPlayer = (CraftPlayer) player;
            EntityPlayer playerHandle = craftPlayer.getHandle();
            if (playerHandle.playerConnection == null) {
                return false;
            }

            WorldServer world = ((CraftWorld) player.getWorld()).getHandle();

            Location location = player.getLocation();
            mount = new FrozenMount(world, location, playerHandle.ad());
            mount.setInvisible(true);
            session.mount = mount;

            playerHandle.playerConnection.sendPacket(new PacketPlayOutSpawnEntityLiving(mount));
            playerHandle.playerConnection.sendPacket(
                    new PacketPlayOutEntityMetadata(mount.getId(), mount.getDataWatcher(), true));
            if (!session.inventoryDetached) {
                playerHandle.playerConnection.sendPacket(
                        new PacketPlayOutAttachEntity(0, playerHandle, mount));
            }

            return true;
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Unable to freeze " + player.getName() + ": " + exception.getMessage());

            if (mount != null) {
                mount.die();
            }

            session.mount = null;
            return false;
        }
    }

    private void destroyVirtualMount(Player player, FreezeSession session, boolean detach) {
        destroyMount(player, session, detach);
    }

    private void destroyMount(Player player, FreezeSession session, boolean detach) {
        FrozenMount mount = session.mount;
        session.mount = null;

        if (mount == null) {
            return;
        }

        EntityPlayer playerHandle = ((CraftPlayer) player).getHandle();
        mount.die();

        if (playerHandle.playerConnection != null && player.isOnline()) {
            if (detach) {
                playerHandle.playerConnection.sendPacket(new PacketPlayOutAttachEntity(0, playerHandle, null));
            }
            playerHandle.playerConnection.sendPacket(new PacketPlayOutEntityDestroy(mount.getId()));
        }
    }

    private void reattachIfFrozen(Player player) {
        FreezeSession session = frozenPlayers.get(player.getUniqueId());
        if (session == null || session.mount == null || session.inventoryDetached || !player.isOnline()) {
            return;
        }

        EntityPlayer playerHandle = ((CraftPlayer) player).getHandle();
        if (playerHandle.playerConnection != null) {
            playerHandle.playerConnection.sendPacket(
                    new PacketPlayOutAttachEntity(0, playerHandle, session.mount));
        }
    }

    private void detachForInventory(Player player, FreezeSession expectedSession) {
        FreezeSession session = frozenPlayers.get(player.getUniqueId());
        if (session != expectedSession || session.mount == null
                || !session.inventoryDetached || !player.isOnline()) {
            return;
        }

        EntityPlayer playerHandle = ((CraftPlayer) player).getHandle();
        if (playerHandle.playerConnection != null) {
            playerHandle.playerConnection.sendPacket(
                    new PacketPlayOutAttachEntity(0, playerHandle, null));
        }
    }

    private void reattachAfterInventory(Player player) {
        FreezeSession session = frozenPlayers.get(player.getUniqueId());
        if (session == null || !session.inventoryDetached) {
            return;
        }

        session.inventoryDetached = false;
        reattachIfFrozen(player);
    }

    private boolean canMount(Player player) {
        return player.isOnline() && !player.isDead() && !player.isInsideVehicle();
    }

    private void requirePrimaryThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("PlayerFreezeHandler must be called from the Bukkit primary thread");
        }
    }

    private static final class FreezeSession {
        private volatile FrozenMount mount;
        private volatile boolean inventoryDetached;
        private int generation;
    }

    /**
     * A packet-only mount whose only job is to hold one frozen player at a
     * fixed point on that player's client. It is never added to the world.
     */
    private static final class FrozenMount extends EntityBat {

        private final double anchorX;
        private final double anchorY;
        private final double anchorZ;

        private FrozenMount(WorldServer world, Location riderLocation, double riderYOffset) {
            super(world);
            this.anchorX = riderLocation.getX();
            this.anchorY = riderLocation.getY()
                    - ae()
                    - riderYOffset
                    + RIDING_VIEW_HEIGHT_COMPENSATION;
            this.anchorZ = riderLocation.getZ();
            keepAtAnchor();
        }

        @Override
        public void h() {
            ticksLived++;
            keepAtAnchor();
        }

        @Override
        public boolean damageEntity(DamageSource source, float amount) {
            return false;
        }

        @Override
        public boolean c(NBTTagCompound compound) {
            return false;
        }

        @Override
        public boolean d(NBTTagCompound compound) {
            return false;
        }

        private void keepAtAnchor() {
            motX = 0.0D;
            motY = 0.0D;
            motZ = 0.0D;
            setPosition(anchorX, anchorY, anchorZ);
        }
    }
}
