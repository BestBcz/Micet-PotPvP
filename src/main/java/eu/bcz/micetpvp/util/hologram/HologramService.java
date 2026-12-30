package eu.bcz.micetpvp.util.hologram;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import eu.bcz.micetpvp.event.npc.PacketPlayerNpc;
import net.frozenorb.qlib.util.EntityUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Main-thread, client-only labels. ViaRewind translates the native 1.8 markers for protocols 4 and 5. */
public final class HologramService implements Listener {
    public static final double LINE_HEIGHT = 0.25D;
    private final JavaPlugin plugin;
    private final Set<Display> active = new HashSet<>();
    private final List<Display> imported = new ArrayList<>();
    private List<LegacyHologramText.Board> definitions = List.of();
    private BukkitTask task;

    public HologramService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        reloadText();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (active.isEmpty()) return;
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!PacketPlayerNpc.isReadyForPackets(player)) continue;
                Location eye = player.getLocation();
                for (Display display : active) display.sync(player, eye);
            }
        }, 1L, 5L);
    }

    public void reloadText() {
        // An installed HD plugin owns its static displays. Never show a second copy.
        var folder = plugin.getDataFolder().toPath().resolveSibling("HolographicDisplays");
        try {
            definitions = Bukkit.getPluginManager().isPluginEnabled("HolographicDisplays") ? List.of()
                    : LegacyHologramText.load(folder, plugin.getLogger()::warning);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().warning("Could not reload " + folder.resolve("database.yml") + ": " + e.getMessage());
            return;
        }
        imported.forEach(Display::delete);
        imported.clear();
        for (World world : Bukkit.getWorlds()) loadWorld(world);
        plugin.getLogger().info("PacketEvents holograms: " + imported.size() + " of " + definitions.size()
                + " legacy text displays loaded.");
    }

    private void loadWorld(World world) {
        for (var board : definitions) {
            if (world.getName().equalsIgnoreCase(board.world())) {
                imported.add(new Display(new Location(world, board.x(), board.y(), board.z()),
                        board.lines(), board.spacing()));
            }
        }
    }

    public Display create(Location location, List<String> lines) {
        return new Display(location, lines, LINE_HEIGHT);
    }

    public Display create(Location location, List<String> lines, Predicate<Player> visibleTo) {
        return new Display(location, lines, LINE_HEIGHT, visibleTo);
    }

    @EventHandler public void loaded(WorldLoadEvent event) {
        loadWorld(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloading(WorldUnloadEvent event) {
        for (Display display : new ArrayList<>(active)) {
            if (display.top.getWorld() == event.getWorld()) display.delete();
        }
        imported.removeIf(display -> display.deleted);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        for (Display display : active) display.viewers.remove(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void respawn(PlayerRespawnEvent event) {
        for (Display display : active) display.hide(event.getPlayer());
    }

    @EventHandler public void changedWorld(PlayerChangedWorldEvent event) {
        for (Display display : active) display.hide(event.getPlayer());
    }

    public void shutdown() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        for (Display display : new ArrayList<>(active)) display.delete();
        imported.clear();
        definitions = List.of();
    }

    public final class Display {
        private final Set<Player> viewers = new HashSet<>();
        private final Predicate<Player> visibleTo;
        private final double spacing;
        private final int[] ids;
        private final String[] text;
        private Location top;
        private boolean deleted;

        private Display(Location location, List<String> lines, double spacing) {
            this(location, lines, spacing, viewer -> true);
        }

        private Display(Location location, List<String> lines, double spacing, Predicate<Player> visibleTo) {
            this.visibleTo = visibleTo;
            this.top = location.clone();
            this.spacing = spacing;
            this.ids = new int[lines.size()];
            this.text = new String[lines.size()];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = EntityUtils.getFakeEntityId();
                text[i] = color(lines.get(i));
            }
            active.add(this);
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (PacketPlayerNpc.isReadyForPackets(player)) sync(player, player.getLocation());
            }
        }

        private void sync(Player player, Location position) {
            boolean watching = viewers.contains(player);
            if (top.getWorld() != position.getWorld()
                    || top.distanceSquared(position) > (watching ? 64 * 64 : 48 * 48)
                    || !visibleTo.test(player)) {
                if (watching) hide(player);
            } else if (viewers.add(player)) {
                for (int i = 0; i < text.length; i++) spawn(player, i);
            }
        }

        private void hide(Player player) {
            if (viewers.remove(player) && ids.length != 0) {
                PacketPlayerNpc.sendPacket(player, new WrapperPlayServerDestroyEntities(ids));
            }
        }

        private Vector3d position(int index) {
            // Marker stands have no body or hitbox. Their name renders half a block above their feet.
            return new Vector3d(top.getX(), top.getY() - 0.5D - index * spacing, top.getZ());
        }

        private void spawn(Player player, int index) {
            if (text[index].isEmpty()) return; // Blank lines keep their spacing without a phantom entity.
            PacketPlayerNpc.sendPacket(player, new WrapperPlayServerSpawnLivingEntity(ids[index],
                    UUID.randomUUID(), EntityTypes.ARMOR_STAND, position(index), 0, 0, 0, new Vector3d(0, 0, 0),
                    List.of(new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20),
                            new EntityData<>(2, EntityDataTypes.STRING, text[index]),
                            new EntityData<>(3, EntityDataTypes.BYTE, (byte) 1),
                            new EntityData<>(10, EntityDataTypes.BYTE, (byte) 0x10))));
        }

        public void setLine(int index, String raw) {
            if (deleted || index < 0 || index >= ids.length) return;
            String value = color(raw);
            String previous = text[index];
            if (value.equals(previous)) return;
            text[index] = value;
            for (Player player : viewers) {
                if (previous.isEmpty()) spawn(player, index);
                else if (value.isEmpty()) {
                    PacketPlayerNpc.sendPacket(player, new WrapperPlayServerDestroyEntities(ids[index]));
                } else {
                    PacketPlayerNpc.sendPacket(player, new WrapperPlayServerEntityMetadata(ids[index],
                            List.of(new EntityData<>(2, EntityDataTypes.STRING, value))));
                }
            }
        }

        public void teleport(Location location) {
            if (deleted || location == null || location.getWorld() == null || top.equals(location)) return;
            top = location.clone();
            for (Player viewer : new ArrayList<>(viewers)) {
                sync(viewer, viewer.getLocation());
                if (!viewers.contains(viewer)) continue;
                for (int i = 0; i < ids.length; i++) {
                    if (!text[i].isEmpty()) PacketPlayerNpc.sendPacket(viewer,
                            new WrapperPlayServerEntityTeleport(ids[i], position(i), 0, 0, false));
                }
            }
        }

        public void delete() {
            if (deleted) return;
            deleted = true;
            active.remove(this);
            for (Player player : new ArrayList<>(viewers)) hide(player);
        }
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }
}
