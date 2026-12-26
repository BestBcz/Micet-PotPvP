package eu.bcz.micetpvp.event.npc;

import com.comphenix.protocol.ProtocolLibrary;
import net.minecraft.server.v1_7_R4.DataWatcher;
import net.minecraft.server.v1_7_R4.Entity;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.EnumProtocol;
import net.minecraft.server.v1_7_R4.MathHelper;
import net.minecraft.server.v1_7_R4.NetworkManager;
import net.minecraft.server.v1_7_R4.Packet;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityDestroy;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityEquipment;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityHeadRotation;
import net.minecraft.server.v1_7_R4.PacketPlayOutNamedEntitySpawn;
import net.minecraft.server.v1_7_R4.PacketPlayOutPlayerInfo;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import net.minecraft.util.com.mojang.authlib.properties.Property;
import net.minecraft.util.io.netty.channel.Channel;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_7_R4.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Pure packet-based Player NPC compatible with both 1.7 (protocol <= 5) and 1.8+ (protocol >= 47).
 * - Never writes entities into chunks and is unaffected by BasicPreventionListener.
 * - On 1.7: omits PlayerInfo so TablistPackets never sees foreign entries (1.7 reads profile from spawn packet).
 * - On 1.8+: sends PlayerInfo ADD -> NamedEntitySpawn -> HeadRotation -> Equipment -> delayed PlayerInfo REMOVE.
 */
public final class PacketPlayerNpc {

    public static final int PROTOCOL_1_8 = 47;

    private static final AtomicInteger FALLBACK_ENTITY_IDS = new AtomicInteger(1_600_000_000);
    private static final Field ENTITY_COUNT_FIELD = findField(Entity.class, "entityCount");
    private static final Field NETWORK_CHANNEL_FIELD = findField(NetworkManager.class, "m");

    private static final Field SPAWN_ID = requireField(PacketPlayOutNamedEntitySpawn.class, "a");
    private static final Field SPAWN_PROFILE = requireField(PacketPlayOutNamedEntitySpawn.class, "b");
    private static final Field SPAWN_X = requireField(PacketPlayOutNamedEntitySpawn.class, "c");
    private static final Field SPAWN_Y = requireField(PacketPlayOutNamedEntitySpawn.class, "d");
    private static final Field SPAWN_Z = requireField(PacketPlayOutNamedEntitySpawn.class, "e");
    private static final Field SPAWN_YAW = requireField(PacketPlayOutNamedEntitySpawn.class, "f");
    private static final Field SPAWN_PITCH = requireField(PacketPlayOutNamedEntitySpawn.class, "g");
    private static final Field SPAWN_ITEM = requireField(PacketPlayOutNamedEntitySpawn.class, "h");
    private static final Field SPAWN_WATCHER = requireField(PacketPlayOutNamedEntitySpawn.class, "i");

    private static final Field INFO_ACTION = requireField(PacketPlayOutPlayerInfo.class, "action");
    private static final Field INFO_PROFILE = requireField(PacketPlayOutPlayerInfo.class, "player");
    private static final Field INFO_GAMEMODE = requireField(PacketPlayOutPlayerInfo.class, "gamemode");
    private static final Field INFO_PING = requireField(PacketPlayOutPlayerInfo.class, "ping");
    private static final Field INFO_USERNAME = requireField(PacketPlayOutPlayerInfo.class, "username");

    private static final Field HEAD_ID = requireField(PacketPlayOutEntityHeadRotation.class, "a");
    private static final Field HEAD_YAW = requireField(PacketPlayOutEntityHeadRotation.class, "b");

    private final int entityId;
    private final GameProfile profile;
    private final Location location;
    private final Material heldItem;

    public PacketPlayerNpc(Location location, String displayName, Material heldItem,
                           String skinTexture, String skinSignature) {
        this.entityId = allocateEntityId();
        this.location = location.clone();
        this.heldItem = heldItem;
        this.profile = new GameProfile(UUID.randomUUID(), clampName(displayName));
        String cleanTexture = sanitizeSkinField(skinTexture);
        String cleanSignature = sanitizeSkinField(skinSignature);
        if (!cleanTexture.isEmpty() && !cleanSignature.isEmpty()) {
            this.profile.getProperties().put("textures",
                    new Property("textures", cleanTexture, cleanSignature));
        }
    }

    public int getEntityId() {
        return entityId;
    }

    public GameProfile getProfile() {
        return profile;
    }

    public Location getLocation() {
        return location.clone();
    }

    public void spawnFor(Player viewer, Plugin plugin, BiConsumer<Player, Packet> sender) {
        spawnFor(viewer, isModernClient(viewer), plugin, sender);
    }

    public void spawnFor(Player viewer, boolean modern, Plugin plugin, BiConsumer<Player, Packet> sender) {
        if (viewer == null || sender == null) {
            return;
        }
        if (modern) {
            sender.accept(viewer, buildPlayerInfoPacket(0));
        }

        sender.accept(viewer, buildNamedEntitySpawnPacket(modern));
        sender.accept(viewer, buildHeadRotationPacket());

        if (heldItem != null && heldItem != Material.AIR) {
            Packet equipment = buildHeldItemEquipmentPacket();
            if (equipment != null) {
                sender.accept(viewer, equipment);
            }
        }

        if (modern) {
            Runnable removeInfo = () -> {
                if (viewer.isOnline()) {
                    sender.accept(viewer, buildPlayerInfoPacket(4));
                }
            };
            if (plugin != null && Bukkit.getScheduler() != null) {
                Bukkit.getScheduler().runTaskLater(plugin, removeInfo, 20L);
            } else {
                removeInfo.run();
            }
        }
    }

    public void destroyFor(Player viewer, BiConsumer<Player, Packet> sender) {
        if (viewer == null || sender == null) {
            return;
        }
        sender.accept(viewer, new PacketPlayOutEntityDestroy(entityId));
    }

    public PacketPlayOutNamedEntitySpawn buildNamedEntitySpawnPacket() {
        return buildNamedEntitySpawnPacket(true);
    }

    public PacketPlayOutNamedEntitySpawn buildNamedEntitySpawnPacket(boolean modern) {
        PacketPlayOutNamedEntitySpawn packet = new PacketPlayOutNamedEntitySpawn();
        try {
            SPAWN_ID.setInt(packet, entityId);
            SPAWN_PROFILE.set(packet, profile);
            SPAWN_X.setInt(packet, MathHelper.floor(location.getX() * 32.0D));
            SPAWN_Y.setInt(packet, MathHelper.floor(location.getY() * 32.0D));
            SPAWN_Z.setInt(packet, MathHelper.floor(location.getZ() * 32.0D));
            SPAWN_YAW.setByte(packet, toAngleByte(location.getYaw()));
            SPAWN_PITCH.setByte(packet, toAngleByte(location.getPitch()));
            SPAWN_ITEM.setInt(packet, heldItem == null ? 0 : heldItem.getId());

            // Match native mSpigot EntityHuman DataWatcher layout. Index 10 is
            // strictly 1.8+ (mSpigot hides it from 1.7 via ProtocolData.HiddenByte)
            // and must never be sent to 1.7 clients.
            DataWatcher watcher = new DataWatcher((Entity) null);
            watcher.a(0, (byte) 0);
            watcher.a(6, 20.0F);
            watcher.a(7, 0);
            watcher.a(8, (byte) 0);
            watcher.a(9, (byte) 0);
            watcher.a(16, (byte) 0);
            watcher.a(17, 0.0F);
            watcher.a(18, 0);
            if (modern) {
                watcher.a(10, (byte) 0x7F); // Show all 1.8 skin overlay layers
            }
            SPAWN_WATCHER.set(packet, watcher);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Failed to build PacketPlayOutNamedEntitySpawn", ex);
        }
        return packet;
    }

    public PacketPlayOutPlayerInfo buildPlayerInfoPacket(int action) {
        PacketPlayOutPlayerInfo packet = new PacketPlayOutPlayerInfo();
        try {
            INFO_ACTION.setInt(packet, action);
            INFO_PROFILE.set(packet, profile);
            INFO_GAMEMODE.setInt(packet, 0);
            INFO_PING.setInt(packet, 0);
            INFO_USERNAME.set(packet, profile.getName());
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Failed to build PacketPlayOutPlayerInfo", ex);
        }
        return packet;
    }

    public PacketPlayOutEntityHeadRotation buildHeadRotationPacket() {
        PacketPlayOutEntityHeadRotation packet = new PacketPlayOutEntityHeadRotation();
        try {
            HEAD_ID.setInt(packet, entityId);
            HEAD_YAW.setByte(packet, toAngleByte(location.getYaw()));
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Failed to build PacketPlayOutEntityHeadRotation", ex);
        }
        return packet;
    }

    public PacketPlayOutEntityEquipment buildHeldItemEquipmentPacket() {
        if (heldItem == null || heldItem == Material.AIR) {
            return null;
        }
        try {
            net.minecraft.server.v1_7_R4.ItemStack nms = CraftItemStack.asNMSCopy(new ItemStack(heldItem));
            return new PacketPlayOutEntityEquipment(entityId, 0, nms);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    public static boolean isReadyForPackets(Player viewer) {
        if (viewer == null || !viewer.isOnline()) {
            return false;
        }
        if (!(viewer instanceof CraftPlayer)) {
            return true;
        }
        EntityPlayer handle = ((CraftPlayer) viewer).getHandle();
        if (handle == null || handle.joining || handle.playerConnection == null
                || handle.playerConnection.isDisconnected()) {
            return false;
        }
        NetworkManager nm = handle.playerConnection.networkManager;
        if (nm == null || !nm.isConnected()) {
            return false;
        }
        if (NETWORK_CHANNEL_FIELD != null) {
            try {
                Object rawChannel = NETWORK_CHANNEL_FIELD.get(nm);
                if (rawChannel instanceof Channel) {
                    Channel channel = (Channel) rawChannel;
                    if (!channel.isOpen()) {
                        return false;
                    }
                    Object protocol = channel.attr(NetworkManager.d).get();
                    if (protocol != null && protocol != EnumProtocol.PLAY) {
                        return false;
                    }
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
        return true;
    }

    public static void sendPacket(Player viewer, Packet packet) {
        if (!(viewer instanceof CraftPlayer) || packet == null || !isReadyForPackets(viewer)) {
            return;
        }
        EntityPlayer handle = ((CraftPlayer) viewer).getHandle();
        if (handle != null && handle.playerConnection != null) {
            handle.playerConnection.sendPacket(packet);
        }
    }

    public static boolean isModernClient(Player viewer) {
        if (viewer instanceof CraftPlayer) {
            EntityPlayer handle = ((CraftPlayer) viewer).getHandle();
            if (handle != null && handle.playerConnection != null && handle.playerConnection.networkManager != null) {
                return handle.playerConnection.networkManager.getVersion() >= PROTOCOL_1_8;
            }
        }
        try {
            if (ProtocolLibrary.getProtocolManager() != null) {
                return ProtocolLibrary.getProtocolManager().getProtocolVersion(viewer) >= PROTOCOL_1_8;
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return false;
    }

    private static byte toAngleByte(float degrees) {
        return (byte) ((int) (degrees * 256.0F / 360.0F));
    }

    static String sanitizeSkinField(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\s+", "");
    }

    static String clampName(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "Tournament";
        }
        int end = Math.min(raw.length(), 16);
        while (end > 1 && raw.charAt(end - 1) == '\u00A7') {
            end--;
        }
        return raw.substring(0, end);
    }

    private static int allocateEntityId() {
        if (ENTITY_COUNT_FIELD != null) {
            try {
                synchronized (Entity.class) {
                    // Match NMS Entity.<init> post-increment (this.id = entityCount++):
                    // consume the current value and advance entityCount past it so the very next
                    // spawned entity (e.g. HolographicDisplays hologram lines) never collides with this NPC.
                    int current = ENTITY_COUNT_FIELD.getInt(null);
                    if (current <= 0) {
                        current = 1;
                    }
                    int next = current + 1;
                    if (next > 0) {
                        ENTITY_COUNT_FIELD.setInt(null, next);
                        return current;
                    }
                }
            } catch (IllegalAccessException ignored) {
            }
        }
        return FALLBACK_ENTITY_IDS.incrementAndGet();
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ignored) {
            return null;
        }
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
