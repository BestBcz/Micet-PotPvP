package eu.revils.revilspvp.kt.redis;

import eu.bcz.micetpvp.MicetPvP;
import java.io.Closeable;
import java.util.function.Function;
import lombok.Getter;
import lombok.Setter;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

@Getter
@Setter
public final class Redis implements Closeable {
    private static final int TIMEOUT = 5000;
    private JedisPool localJedisPool;
    private JedisPool backboneJedisPool;

    public void load(RedisCredentials local, RedisCredentials backbone) {
        localJedisPool = createPool(local, "Redis");
        backboneJedisPool = createPool(backbone, "Backbone Redis");
    }

    private JedisPool createPool(RedisCredentials credentials, String name) {
        try {
            String password = credentials.shouldAuthenticate() ? credentials.getPassword() : null;
            return new JedisPool(new JedisPoolConfig(), credentials.getHost(), credentials.getPort(),
                    TIMEOUT, password, credentials.getDbId());
        } catch (Exception e) {
            MicetPvP.getInstance().getLogger().warning("Couldn't connect to a " + name + " instance at "
                    + credentials.getHost() + ":" + credentials.getPort());
            e.printStackTrace();
            return null;
        }
    }

    @Override
    public void close() {
        if (localJedisPool != null && !localJedisPool.isClosed()) localJedisPool.close();
        if (backboneJedisPool != null && !backboneJedisPool.isClosed()) backboneJedisPool.close();
    }

    public <T> T runRedisCommand(Function<Jedis, T> command) {
        return execute(localJedisPool, "Local", command);
    }

    public <T> T runBackboneRedisCommand(Function<Jedis, T> command) {
        return execute(backboneJedisPool, "Backbone", command);
    }

    private <T> T execute(JedisPool pool, String name, Function<Jedis, T> command) {
        if (pool == null || pool.isClosed()) {
            throw new IllegalStateException(name + " jedis pool couldn't connect or is closed");
        }
        try (Jedis jedis = pool.getResource()) {
            return command.apply(jedis);
        } catch (Exception e) {
            throw new RuntimeException("Could not use resource and return", e);
        }
    }
}
