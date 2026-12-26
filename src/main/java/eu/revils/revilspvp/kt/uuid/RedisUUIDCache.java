package eu.revils.revilspvp.kt.uuid;

import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.MicetPvP;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class RedisUUIDCache extends UUIDCache {
    private static final String KEY = "Cubed:UUIDCache";

    @Override
    public Map<UUID, String> fetchCache() {
        Map<UUID, String> names = new LinkedHashMap<>();
        MicetPvP.getInstance().redis.runRedisCommand(redis -> redis.hgetAll(KEY))
                .forEach((id, name) -> names.put(UUID.fromString(id), name));
        return names;
    }

    @Override
    public void updateCache(UUID uuid, String name) {
        BotStoragePolicy.write(uuid, () ->
                MicetPvP.getInstance().redis.runRedisCommand(redis -> redis.hset(KEY, uuid.toString(), name)));
    }
}
