package eu.bcz.micetpvp.event;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.function.IntConsumer;

/**
 * Main-thread synchronous countdown bound to an EventSession's task lifecycle.
 * Replaces legacy async GameEventCountdown to eliminate off-thread Bukkit API mutations.
 */
public final class EventCountdown {

    private EventCountdown() {
    }

    public static BukkitTask start(Plugin plugin, EventSession session, int durationSeconds,
                                   IntConsumer onSecond, Runnable onComplete) {
        if (durationSeconds <= 0) {
            if (onComplete != null) {
                onComplete.run();
            }
            return null;
        }

        BukkitRunnable runnable = new BukkitRunnable() {
            private int remaining = durationSeconds;

            @Override
            public void run() {
                if (session != null && session.getState() == EventState.ENDED) {
                    cancel();
                    return;
                }
                if (remaining > 0) {
                    if (onSecond != null) {
                        onSecond.accept(remaining);
                    }
                    remaining--;
                    return;
                }
                cancel();
                if (onComplete != null) {
                    onComplete.run();
                }
            }
        };

        BukkitTask task = runnable.runTaskTimer(plugin, 0L, 20L);
        if (session != null) {
            session.trackTask(task);
        }
        return task;
    }
}
