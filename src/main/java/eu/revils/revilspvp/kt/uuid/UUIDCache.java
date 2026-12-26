package eu.revils.revilspvp.kt.uuid;

import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.MicetPvP;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public abstract class UUIDCache implements Listener {
    private volatile ConcurrentHashMap<UUID, String> uuidToName = new ConcurrentHashMap<>();
    private volatile ConcurrentHashMap<String, UUID> nameToUuid = new ConcurrentHashMap<>();

    public void load() {
        ConcurrentHashMap<UUID, String> names = new ConcurrentHashMap<>();
        ConcurrentHashMap<String, UUID> ids = new ConcurrentHashMap<>();
        fetchCache().forEach((uuid, name) -> {
            if (!BotStoragePolicy.isBot(uuid)) {
                names.put(uuid, name);
                ids.put(name.toLowerCase(Locale.ROOT), uuid);
            }
        });
        uuidToName = names;
        nameToUuid = ids;
    }

    public UUID uuid(String name) {
        return nameToUuid.get(name.toLowerCase(Locale.ROOT));
    }

    public String name(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        return player == null ? uuidToName.getOrDefault(uuid, "Unknown") : player.getName();
    }

    public void update(UUID uuid, String name) {
        if (BotStoragePolicy.isBot(uuid)) return;
        String previous = uuidToName.put(uuid, name);
        if (previous != null) nameToUuid.remove(previous.toLowerCase(Locale.ROOT), uuid);
        nameToUuid.put(name.toLowerCase(Locale.ROOT), uuid);
        updateCache(uuid, name);
    }

    public void forget(UUID uuid) {
        uuidToName.remove(uuid);
        nameToUuid.forEach((key, value) -> {
            if (uuid.equals(value)) nameToUuid.remove(key, uuid);
        });
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        MicetPvP plugin = MicetPvP.getInstance();
        UUID uuid = event.getPlayer().getUniqueId();
        String name = event.getPlayer().getName();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> update(uuid, name));
    }

    public abstract Map<UUID, String> fetchCache();

    /** Writes to the backing store. Call asynchronously. */
    public abstract void updateCache(UUID uuid, String name);
}
