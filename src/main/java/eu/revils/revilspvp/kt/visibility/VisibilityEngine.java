package eu.revils.revilspvp.kt.visibility;

import eu.bcz.micetpvp.MicetPvP;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class VisibilityEngine {
    private final Map<String, VisibilityHandler> handlers = new LinkedHashMap<>();
    private final Map<String, OverrideHandler> overrideHandlers = new LinkedHashMap<>();

    public void load() {
        MicetPvP plugin = MicetPvP.getInstance();
        plugin.getServer().getPluginManager().registerEvents(new VisibilityListener(), plugin);
    }

    public void registerHandler(String identifier, VisibilityHandler handler) {
        handlers.put(identifier, handler);
    }

    public void registerOverride(String identifier, OverrideHandler handler) {
        overrideHandlers.put(identifier, handler);
    }

    public void update(Player player) {
        if (handlers.isEmpty() && overrideHandlers.isEmpty()) return;
        updateAllTo(player);
        updateToAll(player);
    }

    @Deprecated
    public void updateAllTo(Player viewer) {
        for (Player target : Bukkit.getOnlinePlayers()) refresh(target, viewer);
    }

    @Deprecated
    public void updateToAll(Player target) {
        for (Player viewer : Bukkit.getOnlinePlayers()) refresh(target, viewer);
    }

    private void refresh(Player target, Player viewer) {
        if (shouldSee(target, viewer)) viewer.showPlayerEntityOnly(target);
        else viewer.hidePlayerEntityOnly(target);
    }

    public boolean treatAsOnline(Player target, Player viewer) {
        return viewer.canSee(target) || !target.hasMetadata("invisible") || viewer.hasPermission("revilspvp.staff");
    }

    private boolean shouldSee(Player target, Player viewer) {
        for (OverrideHandler handler : overrideHandlers.values()) {
            if (handler.getAction(target, viewer) == OverrideAction.SHOW) return true;
        }
        for (VisibilityHandler handler : handlers.values()) {
            if (handler.getAction(target, viewer) == VisibilityAction.HIDE) return false;
        }
        return true;
    }

    public List<String> getDebugInfo(Player target, Player viewer) {
        List<String> debug = new ArrayList<>();
        Boolean visible = null;
        for (Map.Entry<String, OverrideHandler> entry : overrideHandlers.entrySet()) {
            OverrideAction action = entry.getValue().getAction(target, viewer);
            boolean decisive = visible == null && action == OverrideAction.SHOW;
            if (decisive) visible = true;
            debug.add((decisive ? ChatColor.GREEN : ChatColor.GRAY) + "Overriding Handler: " + entry.getKey() + ": " + action);
        }
        for (Map.Entry<String, VisibilityHandler> entry : handlers.entrySet()) {
            VisibilityAction action = entry.getValue().getAction(target, viewer);
            boolean decisive = visible == null && action == VisibilityAction.HIDE;
            if (decisive) visible = false;
            debug.add((decisive ? ChatColor.GREEN : ChatColor.GRAY) + "Normal Handler: " + entry.getKey() + ": " + action);
        }
        debug.add(ChatColor.AQUA + "Result: " + viewer.getName() + (Boolean.FALSE.equals(visible) ? " cannot" : " can")
                + " see " + target.getName());
        return debug;
    }
}
