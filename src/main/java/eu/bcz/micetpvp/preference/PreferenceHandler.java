package eu.bcz.micetpvp.preference;
import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import java.util.*;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
public final class PreferenceHandler implements Listener {
    private final PreferenceStore store = new PreferenceStore(new MongoPreferenceRepository(), (uuid, ex) -> {
        MicetPvP.getInstance().getLogger().log(Level.SEVERE, "Failed to persist preferences for " + uuid, ex);
        if (MicetPvP.getInstance().isEnabled()) Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> {
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) online.sendMessage(ChatColor.RED + "偏好保存失败，本次更改尚未持久化。");
        });
    });
    public PreferenceHandler() { Bukkit.getPluginManager().registerEvents(this, MicetPvP.getInstance()); }
    public PlayerPreferences get(Player player) { return store.get(player.getUniqueId()); }
    public boolean ready(Player player) {
        if (store.ready(player.getUniqueId())) return true;
        player.sendMessage(ChatColor.RED + "偏好加载失败或尚未完成，请重新登录后重试；未覆盖已保存的数据。"); return false;
    }
    public boolean update(Player player, UnaryOperator<PlayerPreferences> change) {
        return ready(player) && store.update(player.getUniqueId(), change);
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void load(AsyncPlayerPreLoginEvent event) {
        try { store.load(event.getUniqueId()); }
        catch (Exception ex) { MicetPvP.getInstance().getLogger().log(Level.SEVERE, "Failed to load preferences for " + event.getUniqueId(), ex); }
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void denied(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) store.unload(event.getUniqueId());
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void deniedLogin(PlayerLoginEvent event) {
        if (event.getResult() != PlayerLoginEvent.Result.ALLOWED) store.unload(event.getPlayer().getUniqueId());
    }
    @EventHandler public void join(PlayerJoinEvent event) { ready(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent event) { store.unload(event.getPlayer().getUniqueId()); }
    public void shutdown() {
        try { if (!store.shutdown()) MicetPvP.getInstance().getLogger().warning("Preference writes still pending at shutdown"); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }
}
