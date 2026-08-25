package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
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

public final class BotLatencyInputListener implements Listener {

    private static final int MAX_LATENCY_MILLIS = 1_000;
    private static final BotLatencyInputListener INSTANCE = new BotLatencyInputListener();

    private final Map<UUID, BotDuelSelection> awaitingInput = new ConcurrentHashMap<>();

    private BotLatencyInputListener() {
    }

    public static BotLatencyInputListener getInstance() {
        return INSTANCE;
    }

    public void beginInput(Player player, KitType kitType, BotDifficulty difficulty) {
        beginInput(player, kitType, difficulty, latencyMillis ->
                BotDuelHandler.getInstance().requestBotDuel(player, kitType, difficulty, latencyMillis));
    }

    public void beginInput(Player player, KitType kitType, BotDifficulty difficulty,
            Callback<Integer> callback) {
        awaitingInput.put(player.getUniqueId(), new BotDuelSelection(callback));
        player.sendMessage(ChatColor.AQUA + "Enter the bot latency in milliseconds (0-"
                + MAX_LATENCY_MILLIS + "), or type " + ChatColor.WHITE + "cancel"
                + ChatColor.AQUA + ".");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        UUID playerUuid = event.getPlayer().getUniqueId();
        if (!awaitingInput.containsKey(playerUuid)) {
            return;
        }

        event.setCancelled(true);
        String input = event.getMessage().trim();
        Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> handleInput(playerUuid, input));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        awaitingInput.remove(event.getPlayer().getUniqueId());
    }

    private void handleInput(UUID playerUuid, String input) {
        BotDuelSelection selection = awaitingInput.get(playerUuid);
        Player player = Bukkit.getPlayer(playerUuid);
        if (selection == null || player == null || !player.isOnline()) {
            awaitingInput.remove(playerUuid);
            return;
        }

        if ("cancel".equalsIgnoreCase(input)) {
            awaitingInput.remove(playerUuid);
            player.sendMessage(ChatColor.GRAY + "Custom bot latency selection cancelled.");
            return;
        }

        final int latencyMillis;
        try {
            latencyMillis = Integer.parseInt(input);
        } catch (NumberFormatException ignored) {
            sendInvalidInputMessage(player);
            return;
        }

        if (latencyMillis < 0 || latencyMillis > MAX_LATENCY_MILLIS) {
            sendInvalidInputMessage(player);
            return;
        }

        awaitingInput.remove(playerUuid);
        selection.callback.callback(latencyMillis);
    }

    private void sendInvalidInputMessage(Player player) {
        player.sendMessage(ChatColor.RED + "Please enter a whole number from 0 to "
                + MAX_LATENCY_MILLIS + ", or type cancel.");
    }

    private static final class BotDuelSelection {

        private final Callback<Integer> callback;

        private BotDuelSelection(Callback<Integer> callback) {
            this.callback = callback;
        }
    }
}
