package eu.bcz.micetpvp.tab;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Accessed only by Bukkit's main thread. */
final class ClickTracker {
    private final Map<UUID, Deque<Long>> clicks = new HashMap<>();

    void record(UUID player, long now) {
        Deque<Long> window = clicks.computeIfAbsent(player, ignored -> new ArrayDeque<>());
        expire(window, now);
        window.addLast(now);
    }

    int count(UUID player, long now) {
        Deque<Long> window = clicks.get(player);
        if (window == null) return 0;
        expire(window, now);
        if (window.isEmpty()) clicks.remove(player);
        return window.size();
    }

    void remove(UUID player) { clicks.remove(player); }
    void clear() { clicks.clear(); }

    private void expire(Deque<Long> window, long now) {
        while (!window.isEmpty() && window.peekFirst() <= now - 1000L) window.removeFirst();
    }
}
