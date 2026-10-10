package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.MicetPvP;
import gg.mineral.bot.identity.BotIdentityProtocol;
import me.activated.core.plugin.AquaCoreAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;

/** Runs validation on the server thread; bot UUIDs are recognized without a database registry. */
public final class BotIdentityBridge {
    private static BotIdentityBridge instance;
    private final MicetPvP plugin = MicetPvP.getInstance();
    private final Map<UUID, Attempt> attempts = new ConcurrentHashMap<>();
    private final Function<byte[], byte[]> signer;

    public BotIdentityBridge() {
        Function<byte[], byte[]> loaded = null;
        try {
            String filename = plugin.getConfig().getString("BotIdentity.SecretFile", "../../forwarding.secret");
            String key = new String(Files.readAllBytes(plugin.getDataFolder().toPath().resolve(filename).normalize()), StandardCharsets.UTF_8);
            if (key.endsWith("\r\n")) key = key.substring(0, key.length()-2);
            else if (key.endsWith("\n")) key = key.substring(0, key.length()-1);
            if (key.isEmpty() || key.indexOf('\0')>=0 || key.indexOf('\r')>=0 || key.indexOf('\n')>=0
                    || key.getBytes(StandardCharsets.UTF_8).length>8192) throw new IllegalArgumentException("Invalid secret file");
            final String secret = key;
            loaded = bytes -> BotIdentityProtocol.sign(secret, bytes);
        } catch (Exception e) {
            plugin.getLogger().warning("Bot identity registration unavailable: configure BotIdentity.SecretFile with the proxy forwarding secret file.");
        }
        this.signer = loaded;
        instance = this;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> attempts.entrySet().removeIf(
                entry -> System.currentTimeMillis()-entry.getValue().registration.timestamp > 60000L), 600L, 600L);
        plugin.getLogger().info("Bot identity protocol v2 enabled=" + (signer != null));
    }

    public static boolean isReady() {
        if (instance == null || instance.signer == null) return false;
        Plugin aqua = Bukkit.getPluginManager().getPlugin("AquaCore");
        if (aqua == null || !aqua.isEnabled()) return false;
        try {
            if (AquaCoreAPI.class.getMethod("isBotIdentity", UUID.class) == null) return false;
            return AquaCoreAPI.isRegistered() && Boolean.TRUE.equals(AquaCoreAPI.class.getMethod("usesStatelessBotIdentities").invoke(AquaCoreAPI.INSTANCE)) && AquaCoreAPI.class.getMethod("registerBotIdentity",
                    UUID.class, String.class, String.class, String.class) != null;
        } catch (ReflectiveOperationException | LinkageError e) { return false; }
    }

    public static boolean isRegisteredBot(UUID uuid) {
        if (!isReady()) return false;
        try { return AquaCoreAPI.INSTANCE.isBotIdentity(uuid); }
        catch (RuntimeException | LinkageError e) { return false; }
    }

    /** Stateless identity check for workers. A failed lookup must never classify a bot as human. */
    public static boolean queryRegisteredBot(UUID uuid) {
        if (uuid == null) throw new IllegalArgumentException("Missing player UUID");
        try {
            if (!AquaCoreAPI.isRegistered() || AquaCoreAPI.INSTANCE == null) {
                throw new IllegalStateException("Bot identity registry is unavailable");
            }
            return AquaCoreAPI.INSTANCE.isBotIdentity(uuid);
        } catch (LinkageError error) {
            throw new IllegalStateException("Bot identity registry API is incompatible", error);
        }
    }

    public void receive(byte[] message) {
        if (signer == null) return; // No unsigned fallback acknowledgement.
        try {
            BotIdentityProtocol.Registration r = BotIdentityProtocol.readRegistration(message, signer);
            r.validate(System.currentTimeMillis());
            PendingBotDuel pending = BotDuelHandler.getInstance().matchPendingDuelByBotName(r.name);
            if (!isReady() || pending == null || !pending.getRequestToken().equals(r.token)
                    || !pending.getPlayerUuid().equals(r.ownerUuid)
                    || !plugin.getRemoteServerName().equals(r.server)) {
                reply(r, false, "INVALID_PENDING_REQUEST"); return;
            }
            Attempt previous = attempts.get(r.id);
            if (previous != null) {
                if (!previous.registration.sameIdentity(r)) { reply(r, false, "CONFLICTING_REGISTRATION"); return; }
                previous.result.thenAccept(ok -> runOnServer(() -> reply(r, ok, ok ? "READY" : "STORAGE_UNAVAILABLE")));
                return;
            }
            Attempt attempt = new Attempt(r);
            attempts.put(r.id, attempt);
            try {
                AquaCoreAPI.INSTANCE.registerBotIdentity(r.botUuid, r.name, r.server, r.token).whenComplete((ok, error) -> {
                    boolean accepted = error == null && Boolean.TRUE.equals(ok);
                    attempt.result.complete(accepted);
                    if (!accepted) attempts.remove(r.id, attempt); // A storage failure may succeed on the next signed retry.
                    runOnServer(() -> reply(r, accepted, accepted ? "READY" : "STORAGE_UNAVAILABLE"));
                });
            } catch (RuntimeException | LinkageError e) {
                attempts.remove(r.id, attempt);
                attempt.result.complete(false);
                reply(r, false, "STORAGE_UNAVAILABLE");
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Rejected bot identity control message: " + e.getMessage());
        }
    }

    private void runOnServer(Runnable job) { if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, job); }
    private void reply(BotIdentityProtocol.Registration r, boolean accepted, String reason) {
        Player carrier = Bukkit.getPlayer(r.ownerUuid);
        if (carrier == null || !carrier.isOnline()) return;
        if (accepted) {
            PendingBotDuel pending = BotDuelHandler.getInstance().matchPendingDuelByBotName(r.name);
            if (pending == null || !pending.getPlayerUuid().equals(r.ownerUuid) || !pending.getRequestToken().equals(r.token)) {
                accepted=false; reason="REQUEST_NO_LONGER_PENDING";
            }
        }
        try { carrier.sendPluginMessage(plugin, "MineralBot", BotIdentityProtocol.reply(r, accepted, reason, signer)); }
        catch (Exception e) { plugin.getLogger().warning("Bot identity acknowledgement could not be sent"); }
    }
    private static final class Attempt {
        final BotIdentityProtocol.Registration registration;
        final CompletableFuture<Boolean> result = new CompletableFuture<>();
        Attempt(BotIdentityProtocol.Registration registration) { this.registration=registration; }
    }
}
