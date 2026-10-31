package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public final class AutomaticRestartHandler {

    private static final long CHECK_INTERVAL_TICKS = 60L * 20L;
    private static final long RESTART_DELAY_NANOS = TimeUnit.HOURS.toNanos(24);

    private final Plugin plugin;
    private final LongSupplier clock;
    private BukkitTask task;
    private long startedAt;

    public AutomaticRestartHandler(MicetPvP plugin) {
        this(plugin, System::nanoTime);
    }

    AutomaticRestartHandler(Plugin plugin, LongSupplier clock) {
        this.plugin = plugin;
        this.clock = clock;
    }

    public void start() {
        if (task != null) return;
        startedAt = clock.getAsLong();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::checkAndRestart,
                CHECK_INTERVAL_TICKS, CHECK_INTERVAL_TICKS);
        plugin.getLogger().info("Automatic server restart scheduled in 24 hours.");
    }

    private void checkAndRestart() {
        if (task == null || clock.getAsLong() - startedAt < RESTART_DELAY_NANOS) return;
        // This task runs synchronously. Check the server's complete live list,
        // including staff, vanished players and bots, immediately before shutdown.
        int onlinePlayers = Bukkit.getOnlinePlayers().size();

        if (onlinePlayers > 0) {
            plugin.getLogger().info("Automatic server restart postponed for 1 minute because "
                    + onlinePlayers + " player(s) are online.");
            return;
        }

        plugin.getLogger().info("No players are online. Stopping the server for the automatic restart.");
        stop();
        Bukkit.shutdown();
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
