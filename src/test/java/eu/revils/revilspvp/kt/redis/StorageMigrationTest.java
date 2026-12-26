package eu.revils.revilspvp.kt.redis;

import eu.revils.revilspvp.kt.uuid.UUIDCache;
import gg.mineral.bot.identity.BotUuid;
import org.junit.Test;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class StorageMigrationTest {
    @Test
    public void borrowedConnectionsReturnToTheirOwnPoolsOnSuccessAndFailure() {
        Redis redis = new Redis();
        JedisPool local = mock(JedisPool.class);
        JedisPool backbone = mock(JedisPool.class);
        Jedis reader = mock(Jedis.class);
        Jedis writer = mock(Jedis.class);
        when(local.getResource()).thenReturn(reader);
        when(backbone.getResource()).thenReturn(writer);
        redis.setLocalJedisPool(local);
        redis.setBackboneJedisPool(backbone);

        assertSame(reader, redis.runRedisCommand(client -> client));
        verify(reader).close();
        RuntimeException failure = new RuntimeException("test");
        try {
            redis.runBackboneRedisCommand(client -> {
                assertSame(writer, client);
                throw failure;
            });
            fail("Expected Redis error");
        } catch (RuntimeException e) {
            assertSame(failure, e.getCause());
        }
        verify(writer).close();
        redis.close();
        verify(local).close();
        verify(backbone).close();
    }

    @Test
    public void renamedPlayersUseUuidValueEqualityAndBotsNeverReachStorage() {
        UUID human = UUID.randomUUID();
        UUID bot = BotUuid.create();
        Map<UUID, String> stored = new HashMap<>();
        stored.put(human, "Alice");
        stored.put(bot, "Ignored");
        Map<UUID, String> writes = new HashMap<>();
        UUIDCache cache = new UUIDCache() {
            @Override public Map<UUID, String> fetchCache() { return stored; }
            @Override public void updateCache(UUID id, String name) { writes.put(id, name); }
        };
        cache.load();
        assertNull(cache.uuid("Ignored"));
        assertEquals(human, cache.uuid("ALICE"));
        cache.update(UUID.fromString(human.toString()), "NewName");
        cache.update(bot, "NotStored");
        assertNull(cache.uuid("Alice"));
        assertNull(cache.uuid("NotStored"));
        assertEquals(human, cache.uuid("newname"));
        assertEquals(1, writes.size());
        assertEquals("NewName", writes.get(human));
        cache.forget(human);
        assertNull(cache.uuid("newname"));
    }
}
