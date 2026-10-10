package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.MicetPvP;
import gg.mineral.bot.identity.BotAdmissionSessions;
import gg.mineral.bot.identity.BotIdentityProtocol;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Function;

/** Signed admission belongs to MicetPvP. UUID persistence protection needs no registration. */
public final class BotIdentityBridge {
    private static BotIdentityBridge instance;
    private final MicetPvP plugin = MicetPvP.getInstance();
    private final BotAdmissionSessions sessions = new BotAdmissionSessions();
    private final Function<byte[], byte[]> signer;
    public BotIdentityBridge() {
        Function<byte[], byte[]> loaded = null;
        Path file = plugin.getDataFolder().toPath().resolve(
                plugin.getConfig().getString("BotIdentity.SecretFile", "../../forwarding.secret")).normalize();
        try {
            String key = BotIdentityProtocol.readSecret(file);
            loaded = bytes -> BotIdentityProtocol.sign(key, bytes);
        } catch (Exception error) {
            plugin.getLogger().warning("Bot authentication unavailable: secret-file=" + file.toAbsolutePath()
                    + " failure=" + error.getClass().getSimpleName() + "; check file access and BotIdentity.SecretFile.");
        }
        signer = loaded;
        instance = this;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> sessions.expire(System.currentTimeMillis()), 600L, 600L);
        plugin.getLogger().info("Bot admission protocol=" + BotIdentityProtocol.VERSION + " secret-loaded="
                + (signer != null) + " persistence=reserved-uuid contract=1.0.0; AquaCore registration is not required.");
    }
    public static boolean isReady() { return instance != null && instance.signer != null; }
    /** Compatibility classification API; this does not authorize a connection. */
    public static boolean isRegisteredBot(UUID uuid) { return BotStoragePolicy.isBot(uuid); }
    public static boolean queryRegisteredBot(UUID uuid) {
        if (uuid == null) throw new IllegalArgumentException("Missing player UUID");
        return BotStoragePolicy.isBot(uuid);
    }
    public static boolean authenticate(PendingBotDuel pending, Player player) {
        return instance != null && pending != null && instance.sessions.authenticate(
                pending.getRequestToken(), player.getUniqueId(), player.getName(), System.currentTimeMillis());
    }
    public static void release(Player player) {
        if (instance == null) return;
        PendingBotDuel pending = BotDuelHandler.getInstance().matchPendingDuelByBotName(player.getName());
        if (pending != null) instance.sessions.release(pending.getRequestToken(), player.getUniqueId());
    }
    public static void forget(String token) { if (instance != null) instance.sessions.forget(token); }
    public static void shutdown() { if (instance != null) { instance.sessions.clear(); instance = null; } }
    public void receive(byte[] message) {
        if (!Bukkit.isPrimaryThread()) {
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> receive(message));
            return;
        }
        if (signer == null) return;
        try {
            BotIdentityProtocol.Registration r = BotIdentityProtocol.readRegistration(message, signer);
            r.validate(System.currentTimeMillis());
            PendingBotDuel pending = BotDuelHandler.getInstance().matchPendingDuelByBotName(r.name);
            Player owner = Bukkit.getPlayer(r.ownerUuid);
            if (pending == null || !pending.getRequestToken().equals(r.token)
                    || !pending.getPlayerUuid().equals(r.ownerUuid) || !plugin.getRemoteServerName().equals(r.server)
                    || owner == null || !owner.isOnline()) {
                reply(r, false, "INVALID_PENDING_REQUEST"); return;
            }
            boolean accepted = sessions.accept(r, System.currentTimeMillis());
            reply(r, accepted, accepted ? "AUTHENTICATED" : "CONFLICTING_REGISTRATION");
        } catch (Exception error) {
            plugin.getLogger().warning("Rejected bot authentication message: " + error.getMessage());
        }
    }
    private void reply(BotIdentityProtocol.Registration r, boolean accepted, String reason) {
        Player carrier = Bukkit.getPlayer(r.ownerUuid);
        if (carrier == null || !carrier.isOnline()) return;
        try { carrier.sendPluginMessage(plugin, "MineralBot", BotIdentityProtocol.reply(r, accepted, reason, signer)); }
        catch (Exception error) { plugin.getLogger().warning("Bot authentication reply failed token=" + r.token); }
    }
}
