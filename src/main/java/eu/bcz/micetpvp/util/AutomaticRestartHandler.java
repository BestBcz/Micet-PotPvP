package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;

public final class AutomaticRestartHandler {

    private static final long TICKS_PER_HOUR = 60L * 60L * 20L;
    private static final long RESTART_DELAY_TICKS = 24L * TICKS_PER_HOUR;

    private final MicetPvP plugin;

    public AutomaticRestartHandler(MicetPvP plugin) {
        this.plugin = plugin;
    }

    public void start() {
        scheduleCheck(RESTART_DELAY_TICKS);
        plugin.getLogger().info("Automatic server restart scheduled in 24 hours.");
    }

    private void checkAndRestart() {
        int onlinePlayers = Bukkit.getOnlinePlayers().size();

        if (onlinePlayers > 0) {
            plugin.getLogger().info("Automatic server restart postponed for 1 hour because "
                    + onlinePlayers + " player(s) are online.");
            scheduleCheck(TICKS_PER_HOUR);
            return;
        }

        plugin.getLogger().info("No players are online. Stopping the server for the automatic restart.");
        Bukkit.shutdown();
    }

    private void scheduleCheck(long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, this::checkAndRestart, delayTicks);
    }
}
