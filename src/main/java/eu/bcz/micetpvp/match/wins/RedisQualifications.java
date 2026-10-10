package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.listener.RankedMatchQualificationListener;
import redis.clients.jedis.*;
import java.util.*;

final class RedisQualifications implements MatchWinMigration.Qualifications {
    private final Jedis redis;
    RedisQualifications(Jedis redis) { this.redis = redis; }

    @Override public Set<UUID> players() {
        Set<UUID> players = new LinkedHashSet<>();
        String prefix = RankedMatchQualificationListener.KEY_PREFIX;
        ScanParams params = new ScanParams().match(prefix + "*").count(500);
        String cursor = "0";
        do {
            ScanResult<String> result = redis.scan(cursor, params);
            for (String key : result.getResult()) {
                try { players.add(UUID.fromString(key.substring(prefix.length()))); }
                catch (IllegalArgumentException malformedKey) { /* Leave unrelated/malformed keys alone. */ }
            }
            cursor = result.getStringCursor();
        } while (!"0".equals(cursor));
        return players;
    }

    @Override public void set(UUID uuid, long wins) {
        eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.write(uuid, () ->
                redis.set(RankedMatchQualificationListener.KEY_PREFIX + uuid, Long.toString(wins)));
    }
    @Override public void delete(UUID uuid) { redis.del(RankedMatchQualificationListener.KEY_PREFIX + uuid); }
}
