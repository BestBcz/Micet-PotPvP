package eu.bcz.micetpvp.preference;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** The IO queue outlives cache entries, so reconnect cannot race an older save. */
public final class PreferenceStore {
    private final Map<UUID, PlayerPreferences> cache = new ConcurrentHashMap<>();
    private final PreferenceRepository repository;
    private final BiConsumer<UUID, Exception> failures;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    public PreferenceStore(PreferenceRepository repository, BiConsumer<UUID, Exception> failures) {
        this.repository = repository; this.failures = failures;
    }
    public void load(UUID uuid) throws Exception {
        cache.remove(uuid);
        cache.put(uuid, io.submit(() -> repository.load(uuid)).get());
    }
    public PlayerPreferences get(UUID uuid) { return cache.getOrDefault(uuid, new PlayerPreferences()); }
    public boolean ready(UUID uuid) { return cache.containsKey(uuid); }
    public synchronized boolean update(UUID uuid, UnaryOperator<PlayerPreferences> change) {
        if (!ready(uuid)) return false;
        PlayerPreferences snapshot = change.apply(cache.get(uuid));
        cache.put(uuid, snapshot);
        io.execute(() -> {
            try { repository.save(uuid, snapshot); }
            catch (Exception ex) { failures.accept(uuid, ex); }
        });
        return true;
    }
    public void unload(UUID uuid) { cache.remove(uuid); }
    public boolean shutdown() throws InterruptedException {
        io.shutdown(); return io.awaitTermination(10, TimeUnit.SECONDS);
    }
}
