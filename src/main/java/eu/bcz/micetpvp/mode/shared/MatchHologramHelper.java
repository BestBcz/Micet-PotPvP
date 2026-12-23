package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Optional, reflection-backed HolographicDisplays 2.x helper scoped to a single
 * match so dynamic holograms (TNT countdowns, Emerald Rush lives & generators)
 * render on both 1.7 and 1.8 clients and are always deleted on match cleanup.
 */
public final class MatchHologramHelper {

    private static volatile Bridge cachedBridge;
    private static volatile boolean bridgeResolved;

    private final Set<Handle> activeHandles = new HashSet<>();

    public Handle create(Location location, String... lines) {
        if (location == null || location.getWorld() == null) {
            return Handle.NOOP;
        }

        Bridge bridge = resolveBridge();
        MicetPvP plugin = MicetPvP.getInstance();
        if (bridge == null || plugin == null) {
            return Handle.NOOP;
        }

        try {
            Object hologram = bridge.createHologram.invoke(null, plugin, location);
            List<Object> textLines = new ArrayList<>();
            if (lines != null) {
                for (String line : lines) {
                    textLines.add(bridge.appendTextLine.invoke(hologram, color(line)));
                }
            }
            Handle handle = new Handle(this, bridge, hologram, textLines);
            activeHandles.add(handle);
            return handle;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return Handle.NOOP;
        }
    }

    public void clearAll() {
        List<Handle> copy = new ArrayList<>(activeHandles);
        activeHandles.clear();
        for (Handle handle : copy) {
            handle.deleteInternal();
        }
    }

    private void untrack(Handle handle) {
        activeHandles.remove(handle);
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    private static Bridge resolveBridge() {
        if (bridgeResolved) {
            return cachedBridge;
        }

        synchronized (MatchHologramHelper.class) {
            if (bridgeResolved) {
                return cachedBridge;
            }
            try {
                if (Bukkit.getServer() == null || Bukkit.getPluginManager() == null) {
                    return null;
                }
                Plugin hd = Bukkit.getPluginManager().getPlugin("HolographicDisplays");
                if (hd != null && hd.isEnabled()) {
                    cachedBridge = new Bridge(hd);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                cachedBridge = null;
            } finally {
                bridgeResolved = true;
            }
            return cachedBridge;
        }
    }

    private static final class Bridge {
        final Method createHologram;
        final Method appendTextLine;
        final Method setText;
        final Method teleport;
        final Method delete;

        Bridge(Plugin hd) throws ReflectiveOperationException {
            ClassLoader cl = hd.getClass().getClassLoader();
            Class<?> api = Class.forName("com.gmail.filoghost.holographicdisplays.api.HologramsAPI", true, cl);
            Class<?> hologram = Class.forName("com.gmail.filoghost.holographicdisplays.api.Hologram", true, cl);
            Class<?> textLine = Class.forName("com.gmail.filoghost.holographicdisplays.api.line.TextLine", true, cl);

            this.createHologram = api.getMethod("createHologram", Plugin.class, Location.class);
            this.appendTextLine = hologram.getMethod("appendTextLine", String.class);
            this.setText = textLine.getMethod("setText", String.class);
            this.delete = hologram.getMethod("delete");

            Method tp = null;
            try {
                tp = hologram.getMethod("teleport", Location.class);
            } catch (NoSuchMethodException ignored) {
            }
            this.teleport = tp;
        }
    }

    public static final class Handle {
        public static final Handle NOOP = new Handle(null, null, null, null);

        private final MatchHologramHelper owner;
        private final Bridge bridge;
        private final Object hologram;
        private final List<Object> lines;
        private boolean deleted;

        private Handle(MatchHologramHelper owner, Bridge bridge, Object hologram, List<Object> lines) {
            this.owner = owner;
            this.bridge = bridge;
            this.hologram = hologram;
            this.lines = lines;
            this.deleted = hologram == null;
        }

        public void setLine(int index, String text) {
            if (deleted || bridge == null || lines == null || index < 0 || index >= lines.size()) {
                return;
            }
            try {
                bridge.setText.invoke(lines.get(index), color(text));
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }

        public void teleport(Location location) {
            if (deleted || bridge == null || bridge.teleport == null || location == null) {
                return;
            }
            try {
                bridge.teleport.invoke(hologram, location);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }

        public void delete() {
            if (owner != null) {
                owner.untrack(this);
            }
            deleteInternal();
        }

        private void deleteInternal() {
            if (deleted || bridge == null) {
                return;
            }
            deleted = true;
            try {
                bridge.delete.invoke(hologram);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }
}
