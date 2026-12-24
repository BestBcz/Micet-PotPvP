package eu.bcz.micetpvp.util.hologram;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Reflection bridge for optional HolographicDisplays 2.x integration.
 * Keeps the plugin loadable without shading or requiring the HolographicDisplays API jar.
 */
public final class HolographicDisplaysBridge {

    private final Method createHologram;
    private final Method appendTextLine;
    private final Method setText;
    private final Method deleteHologram;
    private final Method clearLines;
    private final Method teleport;
    private final Method getHeight;

    private HolographicDisplaysBridge(Plugin holographicDisplays) throws ReflectiveOperationException {
        ClassLoader classLoader = holographicDisplays.getClass().getClassLoader();
        Class<?> apiClass = Class.forName(
                "com.gmail.filoghost.holographicdisplays.api.HologramsAPI", true, classLoader);
        Class<?> hologramClass = Class.forName(
                "com.gmail.filoghost.holographicdisplays.api.Hologram", true, classLoader);
        Class<?> textLineClass = Class.forName(
                "com.gmail.filoghost.holographicdisplays.api.line.TextLine", true, classLoader);

        createHologram = apiClass.getMethod("createHologram", Plugin.class, Location.class);
        appendTextLine = hologramClass.getMethod("appendTextLine", String.class);
        setText = textLineClass.getMethod("setText", String.class);
        deleteHologram = hologramClass.getMethod("delete");
        clearLines = findOptionalMethod(hologramClass, "clearLines");
        teleport = findOptionalMethod(hologramClass, "teleport", Location.class);
        getHeight = findOptionalMethod(hologramClass, "getHeight");
    }

    public static HolographicDisplaysBridge hook(Plugin holographicDisplays) throws ReflectiveOperationException {
        return new HolographicDisplaysBridge(holographicDisplays);
    }

    public static HolographicDisplaysBridge hookIfPresent(Plugin owner) {
        Plugin hd = Bukkit.getPluginManager().getPlugin("HolographicDisplays");
        if (hd == null || !hd.isEnabled()) {
            return null;
        }
        try {
            return new HolographicDisplaysBridge(hd);
        } catch (ReflectiveOperationException ex) {
            if (owner != null) {
                owner.getLogger().warning("Unsupported HolographicDisplays API: " + rootMessage(ex));
            }
            return null;
        }
    }

    public Object createHologram(Plugin owner, Location location) throws ReflectiveOperationException {
        return createHologram.invoke(null, owner, location);
    }

    public Object appendTextLine(Object hologram, String text) throws ReflectiveOperationException {
        return appendTextLine.invoke(hologram, text);
    }

    public void setText(Object textLine, String text) throws ReflectiveOperationException {
        setText.invoke(textLine, text);
    }

    public void clearLines(Object hologram) throws ReflectiveOperationException {
        if (clearLines != null && hologram != null) {
            clearLines.invoke(hologram);
        }
    }

    public void teleport(Object hologram, Location location) throws ReflectiveOperationException {
        if (teleport != null && hologram != null && location != null) {
            teleport.invoke(hologram, location);
        }
    }

    public double getHeight(Object hologram, double fallback) {
        if (getHeight != null && hologram != null) {
            try {
                Object value = getHeight.invoke(hologram);
                if (value instanceof Number) {
                    double measured = ((Number) value).doubleValue();
                    if (measured > 0.1D) {
                        return measured;
                    }
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return fallback;
    }

    public void deleteHologram(Object hologram) throws ReflectiveOperationException {
        if (hologram != null) {
            deleteHologram.invoke(hologram);
        }
    }

    public static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof InvocationTargetException && current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private static Method findOptionalMethod(Class<?> owner, String name, Class<?>... params) {
        try {
            return owner.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }
}
