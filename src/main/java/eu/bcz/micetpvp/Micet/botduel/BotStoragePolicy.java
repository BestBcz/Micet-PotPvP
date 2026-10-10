package eu.bcz.micetpvp.Micet.botduel;

import gg.mineral.bot.identity.BotPersistenceGuard;
import java.util.*;

/** This policy is safe on workers, before authentication, after logout and without AquaCore. */
public final class BotStoragePolicy {
    private static final BotPersistenceGuard GUARD = new BotPersistenceGuard();
    private BotStoragePolicy() { }
    public static boolean isBot(UUID uuid) { return GUARD.check(uuid); }
    public static boolean hasBots(Collection<UUID> uuids) { return uuids.stream().anyMatch(GUARD::check); }
    public static void write(UUID uuid, Runnable action) { GUARD.persist(uuid, () -> { action.run(); return true; }); }
    public static void write(Collection<UUID> uuids, Runnable action) { GUARD.persist(uuids, () -> { action.run(); return true; }); }
    public static void quarantine(UUID uuid) { GUARD.markBot(uuid); }
    public static void coordinate(UUID uuid, Runnable action) { GUARD.coordinate(uuid, () -> { action.run(); return true; }); }
}
