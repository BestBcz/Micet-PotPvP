package eu.bcz.micetpvp.nomisplace;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class KbInputListener implements Listener {
    private static final KbInputListener INSTANCE = new KbInputListener();
    private final Map<UUID, Callback<KbSelection>> pending = new ConcurrentHashMap<>();
    private KbInputListener() {}
    public static KbInputListener getInstance() { return INSTANCE; }

    public void begin(Player player, Callback<KbSelection> callback) {
        pending.put(player.getUniqueId(), callback);
        player.sendMessage(ChatColor.AQUA + "Enter: horizontal vertical verticalLimit (three finite numbers), or cancel.");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (!pending.containsKey(uuid)) return;
        event.setCancelled(true);
        String input = event.getMessage().trim();
        Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> handle(uuid, input));
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { pending.remove(event.getPlayer().getUniqueId()); }

    private void handle(UUID uuid, String input) {
        Callback<KbSelection> callback = pending.get(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (callback == null || player == null || !player.isOnline()) { pending.remove(uuid); return; }
        if ("cancel".equalsIgnoreCase(input)) {
            pending.remove(uuid);
            player.sendMessage(ChatColor.GRAY + "Custom KB selection cancelled.");
            return;
        }
        try {
            KbSelection selection = KbSelection.parseCustomInput(input);
            pending.remove(uuid);
            callback.callback(selection);
        } catch (IllegalArgumentException exception) {
            player.sendMessage(ChatColor.RED + exception.getMessage());
        }
    }
}
