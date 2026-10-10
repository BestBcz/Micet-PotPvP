package eu.bcz.micetpvp.testutil;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.MicetPvP;
import com.mongodb.client.*;
import eu.bcz.micetpvp.match.*;
import sun.misc.Unsafe;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.*;

public final class MatchFixtures {
    private MatchFixtures() { }
    public static <T> T allocate(Class<T> type) throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true);
        return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
    }
    public static void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }
    public static KitType kit() throws Exception {
        Field instance = MicetPvP.class.getDeclaredField("instance"); instance.setAccessible(true);
        Object previous = instance.get(null);
        MicetPvP plugin = allocate(MicetPvP.class);
        Object cursor = emptyProxy(MongoCursor.class, null);
        Object iterable = emptyProxy(FindIterable.class, cursor);
        Object collection = emptyProxy(MongoCollection.class, iterable);
        set(plugin, "mongoDatabase", emptyProxy(MongoDatabase.class, collection));
        instance.set(null, plugin);
        try {
            KitType kit = allocate(KitType.class);
            set(kit, "id", "TEST"); set(kit, "displayName", "Test kit");
            return kit;
        } finally { instance.set(null, previous); }
    }
    private static Object emptyProxy(Class<?> type, Object next) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, method, args) -> {
            if (method.getName().equals("getCollection") || method.getName().equals("find")
                    || method.getName().equals("iterator")) return next;
            if (method.getReturnType() == boolean.class) return false;
            return null;
        });
    }
    @SafeVarargs public static Match match(KitType kit, MatchContext context, boolean ranked,
                                           int winner, List<UUID>... members) throws Exception {
        Match match = allocate(Match.class);
        List<MatchTeam> teams = new ArrayList<>();
        for (List<UUID> team : members) teams.add(new MatchTeam(team));
        set(match, "teams", teams); set(match, "winner", winner < 0 ? null : teams.get(winner));
        set(match, "ranked", ranked); set(match, "context", context); set(match, "historyId", UUID.randomUUID());
        set(match, "kitType", kit); set(match, "postMatchPlayers", new HashMap<>());
        set(match, "startedAt", new Date(1000)); set(match, "endedAt", new Date(2000));
        set(match, "endReason", MatchEndReason.ENEMIES_ELIMINATED);
        return match;
    }
}
