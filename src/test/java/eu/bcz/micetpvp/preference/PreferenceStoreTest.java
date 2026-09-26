package eu.bcz.micetpvp.preference;
import org.junit.Test;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;
public class PreferenceStoreTest {
    @Test public void orderedWritesSurviveUnloadAndReconnect() throws Exception {
        UUID uuid = UUID.randomUUID();
        List<Integer> writes = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        PreferenceRepository repository = new PreferenceRepository() {
            PlayerPreferences record = new PlayerPreferences();
            public PlayerPreferences load(UUID id) { return record; }
            public void save(UUID id, PlayerPreferences snapshot) throws IOException {
                if (snapshot.getLatency() == 20) {
                    entered.countDown();
                    try { if (!release.await(5, TimeUnit.SECONDS)) throw new IOException("timeout"); }
                    catch (InterruptedException ex) { throw new IOException(ex); }
                }
                writes.add(snapshot.getLatency()); record = snapshot;
            }
        };
        PreferenceStore store = new PreferenceStore(repository, (id, ex) -> fail(ex.toString()));
        try {
            store.load(uuid); assertTrue(store.update(uuid, p -> p.withLatency(20, true)));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            store.update(uuid, p -> p.withLatency(80, false)); store.unload(uuid);
            release.countDown(); store.load(uuid);
            assertEquals(Arrays.asList(20, 80), writes); assertEquals(80, store.get(uuid).getLatency());
            assertFalse(store.get(uuid).isShowLatency());
        } finally { release.countDown(); assertTrue(store.shutdown()); }
    }
    @Test public void failedLoadCannotOverwriteOriginalRecord() throws Exception {
        int[] saves = {0};
        PreferenceStore store = new PreferenceStore(new PreferenceRepository() {
            public PlayerPreferences load(UUID uuid) throws IOException { throw new IOException("unavailable"); }
            public void save(UUID uuid, PlayerPreferences snapshot) { saves[0]++; }
        }, (id, ex) -> {});
        try {
            UUID uuid = UUID.randomUUID();
            try { store.load(uuid); fail(); } catch (ExecutionException expected) {}
            assertFalse(store.ready(uuid)); assertFalse(store.update(uuid, p -> p.withLatency(60, false)));
        } finally { assertTrue(store.shutdown()); }
        assertEquals(0, saves[0]);
    }
    @Test public void writeFailureIsReportedWithoutLosingNewerSnapshot() throws Exception {
        List<Exception> failures = Collections.synchronizedList(new ArrayList<>());
        PreferenceStore store = new PreferenceStore(new PreferenceRepository() {
            public PlayerPreferences load(UUID uuid) { return new PlayerPreferences(); }
            public void save(UUID uuid, PlayerPreferences snapshot) throws IOException { throw new IOException("offline"); }
        }, (uuid, ex) -> failures.add(ex));
        UUID uuid = UUID.randomUUID(); store.load(uuid);
        store.update(uuid, p -> p.withLatency(40, true)); store.update(uuid, p -> p.withLatency(60, false));
        assertTrue(store.shutdown()); assertEquals(2, failures.size()); assertEquals(60, store.get(uuid).getLatency());
    }
}
