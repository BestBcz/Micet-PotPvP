package eu.bcz.micetpvp.event.npc;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.player.*;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo.Action;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo.PlayerData;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.frozenorb.qlib.util.EntityUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Emit native 1.8 packets. ViaRewind needs the signed profile before translating spawn. */
public final class PacketPlayerNpc {
    private final Map<Player, Object> pending = new IdentityHashMap<>();
    private final int entityId;
    private final GameProfile profile;
    private final Location location;
    private final Material heldItem;

    public PacketPlayerNpc(Location location, String displayName, Material heldItem,
                           String skinTexture, String skinSignature) {
        this.entityId = EntityUtils.getFakeEntityId();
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

    public boolean inRange(Player viewer) {
        return viewer.isOnline() && viewer.getWorld() == location.getWorld()
                && viewer.getLocation().distanceSquared(location) < 36.0D;
    }

    public void spawnFor(Player viewer, Plugin plugin, BiConsumer<Player, PacketWrapper<?>> sender) {
        if (viewer == null || sender == null) return;
        Object token = new Object();
        pending.put(viewer, token);
        sender.accept(viewer, info(Action.ADD_PLAYER));
        sender.accept(viewer, buildNamedEntitySpawnPacket());
        sender.accept(viewer, new WrapperPlayServerEntityHeadLook(entityId, location.getYaw()));
        if (heldItem != null && heldItem != Material.AIR) {
            var stack = SpigotConversionUtil.fromBukkitItemStack(new ItemStack(heldItem));
            sender.accept(viewer, new WrapperPlayServerEntityEquipment(entityId,
                    List.of(new Equipment(EquipmentSlot.MAIN_HAND, stack))));
        }
        Runnable remove = () -> {
            if (pending.remove(viewer, token) && viewer.isOnline()) sender.accept(viewer, info(Action.REMOVE_PLAYER));
        };
        if (plugin == null) remove.run();
        else Bukkit.getScheduler().runTaskLater(plugin, remove, 20L);
    }

    public void destroyFor(Player viewer, BiConsumer<Player, PacketWrapper<?>> sender) {
        if (viewer == null || sender == null) return;
        sender.accept(viewer, new WrapperPlayServerDestroyEntities(entityId));
        if (pending.remove(viewer) != null) sender.accept(viewer, info(Action.REMOVE_PLAYER));
    }

    public WrapperPlayServerSpawnPlayer buildNamedEntitySpawnPacket() {
        return new WrapperPlayServerSpawnPlayer(entityId, profile.getId(),
                new Vector3d(location.getX(), location.getY(), location.getZ()),
                location.getYaw(), location.getPitch(), List.of(
                new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0),
                new EntityData<>(6, EntityDataTypes.FLOAT, 20F),
                new EntityData<>(10, EntityDataTypes.BYTE, (byte) 0x7f)));
    }

    public WrapperPlayServerPlayerInfo info(Action action) {
        List<TextureProperty> textures = profile.getProperties().values().stream()
                .map(p -> new TextureProperty(p.getName(), p.getValue(), p.getSignature())).toList();
        UserProfile user = new UserProfile(profile.getId(), profile.getName(), textures);
        return new WrapperPlayServerPlayerInfo(action, new PlayerData(null, user, GameMode.SURVIVAL, 0));
    }

    public static boolean isReadyForPackets(Player viewer) {
        if (viewer == null || !viewer.isOnline() || PacketEvents.getAPI() == null) return false;
        var user = PacketEvents.getAPI().getPlayerManager().getUser(viewer);
        return user != null && user.getEncoderState() == ConnectionState.PLAY;
    }

    public static void sendPacket(Player viewer, PacketWrapper<?> packet) {
        if (packet != null && isReadyForPackets(viewer)) {
            PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
        }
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
}
