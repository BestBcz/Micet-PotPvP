package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.collect.ImmutableList;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class BotDuelHandler {

    private static final String GRIM_BYPASS_PERMISSION = "beloti.bypass";
    private static final String FF_BYPASS_PERMISSION = "fairfight.bypass";
    private static final String VERUS_BYPASS_PERMISSION = "verus.bypass";
    private static final String REQUEST_TOKEN_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int REQUEST_TOKEN_LENGTH = 4;
    private static final long PENDING_TIMEOUT_MILLIS = 12_000L;

    private static final BotDuelHandler instance = new BotDuelHandler();

    private final Map<UUID, PendingBotDuel> pendingBotDuels = new ConcurrentHashMap<>();
    private final Map<UUID, Match> activeBotMatches = new ConcurrentHashMap<>();
    private final Map<UUID, PendingBotDuel> activeBotDuels = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> botTargets = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> botBypassAttachments = new ConcurrentHashMap<>();
    private BukkitTask pendingCleanupTask;

    private BotDuelHandler() {
    }

    public static BotDuelHandler getInstance() {
        return instance;
    }

    public PendingBotDuel registerPendingDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty,
            int latencyMillis) {
        PendingBotDuel pendingDuel = new PendingBotDuel(
                playerUuid,
                kitTypeId,
                difficulty,
                latencyMillis,
                generateRequestToken()
        );
        pendingBotDuels.put(playerUuid, pendingDuel);
        return pendingDuel;
    }

    public boolean hasPendingDuel(UUID playerUuid) {
        return pendingBotDuels.containsKey(playerUuid);
    }

    public PendingBotDuel getPendingDuel(UUID playerUuid) {
        return pendingBotDuels.get(playerUuid);
    }

    public PendingBotDuel consumePendingDuel(UUID playerUuid) {
        return pendingBotDuels.remove(playerUuid);
    }

    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty) {
        return requestBotDuel(player, kitType, difficulty, 0);
    }

    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty,
            int latencyMillis) {
        if (player == null || !player.isOnline()) {
            return null;
        }

        if (kitType == null || difficulty == null) {
            player.sendMessage(ChatColor.RED + "Invalid bot duel request.");
            return null;
        }

        if (!kitType.isBotDuelEnabled()) {
            player.sendMessage(ChatColor.RED + "This kit is currently disabled for bot duels.");
            return null;
        }

        if (latencyMillis < 0) {
            player.sendMessage(ChatColor.RED + "Bot latency cannot be negative.");
            return null;
        }

        if (hasPendingDuel(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You already have a pending bot duel request. Please wait...");
            return null;
        }

        PendingBotDuel pendingDuel = registerPendingDuel(
                player.getUniqueId(),
                kitType.getId(),
                difficulty,
                latencyMillis
        );

        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDuel");
            out.writeUTF(player.getUniqueId().toString());
            out.writeUTF(MicetPvP.getInstance().getRemoteServerName());
            out.writeUTF(kitType.getId());
            out.writeUTF(difficulty.getId());
            out.writeUTF(pendingDuel.getRequestToken());
            out.writeInt(latencyMillis);

            player.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
            player.sendMessage(ChatColor.AQUA + "Requesting bot duel... ("
                    + ChatColor.stripColor(kitType.getDisplayName())
                    + ", "
                    + difficulty.getFormattedName()
                    + ", "
                    + latencyMillis
                    + "ms"
                    + ChatColor.AQUA
                    + ")");
            player.sendMessage(ChatColor.GRAY + "A "
                    + difficulty.getFormattedName()
                    + ChatColor.GRAY
                    + " bot opponent will join shortly...");
            return pendingDuel;
        } catch (Exception e) {
            player.sendMessage(ChatColor.RED + "Failed to send bot duel request.");
            consumePendingDuel(player.getUniqueId());
            e.printStackTrace();
            return null;
        }
    }

    public boolean failPendingDuel(UUID playerUuid, String requestToken, String message) {
        PendingBotDuel pendingDuel = pendingBotDuels.get(playerUuid);
        if (pendingDuel == null) {
            return false;
        }

        if (requestToken != null && !requestToken.isEmpty()
                && !pendingDuel.getRequestToken().equalsIgnoreCase(requestToken)) {
            return false;
        }

        if (!pendingBotDuels.remove(playerUuid, pendingDuel)) {
            return false;
        }

        Player player = Bukkit.getPlayer(playerUuid);
        if (player != null && player.isOnline() && message != null && !message.isEmpty()) {
            player.sendMessage(message);
        }
        return true;
    }

    public PendingBotDuel matchPendingDuelByBotName(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }

        for (PendingBotDuel pendingDuel : pendingBotDuels.values()) {
            if (pendingDuel != null && pendingDuel.matchesBotUsername(username)) {
                return pendingDuel;
            }
        }

        return null;
    }

    public boolean isBotInMatch(UUID uuid) {
        return activeBotMatches.containsKey(uuid);
    }

    public void grantAntiCheatBypass(Player bot) {
        if (bot == null) {
            return;
        }

        botBypassAttachments.computeIfAbsent(bot.getUniqueId(), ignored -> {
            PermissionAttachment attachment = bot.addAttachment(MicetPvP.getInstance());
            attachment.setPermission(GRIM_BYPASS_PERMISSION, true);
            attachment.setPermission(FF_BYPASS_PERMISSION, true);
            attachment.setPermission(VERUS_BYPASS_PERMISSION, true);
            return attachment;
        });
    }

    public void revokeAntiCheatBypass(Player player) {
        if (player == null) {
            return;
        }

        PermissionAttachment attachment = botBypassAttachments.remove(player.getUniqueId());
        if (attachment != null) {
            player.removeAttachment(attachment);
        }
    }

    public void revokeAllAntiCheatBypasses() {
        for (Map.Entry<UUID, PermissionAttachment> entry : botBypassAttachments.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) {
                player.removeAttachment(entry.getValue());
            }
        }
        botBypassAttachments.clear();
    }

    public boolean startBotMatch(Player player, Player bot, PendingBotDuel pendingDuel) {
        if (pendingDuel == null) {
            player.sendMessage(ChatColor.RED + "Invalid bot duel request.");
            return false;
        }

        return startBotMatch(player, bot, pendingDuel.getKitTypeId(), pendingDuel);
    }

    public boolean startBotMatch(Player player, Player bot, String kitTypeId) {
        return startBotMatch(player, bot, kitTypeId, null);
    }

    private boolean startBotMatch(Player player, Player bot, String kitTypeId, PendingBotDuel pendingDuel) {
        KitType kitType = KitType.byId(kitTypeId);
        if (kitType == null) {
            player.sendMessage(ChatColor.RED + "Invalid kit type: " + kitTypeId);
            return false;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        MatchTeam playerTeam = new MatchTeam(player.getUniqueId());
        MatchTeam botTeam = new MatchTeam(bot.getUniqueId());

        try {
            Match match = matchHandler.startMatch(
                    ImmutableList.of(playerTeam, botTeam),
                    kitType,
                    false,
                    false
            );

            if (match != null) {
                activeBotMatches.put(bot.getUniqueId(), match);
                if (pendingDuel != null) {
                    activeBotDuels.put(bot.getUniqueId(), pendingDuel);
                }
                botTargets.put(bot.getUniqueId(), player.getUniqueId());
                return true;
            }

            player.sendMessage(ChatColor.RED + "Failed to start bot duel. A participant is offline or no arenas are available.");
            return false;
        } catch (IllegalArgumentException e) {
            player.sendMessage(ChatColor.RED + "Failed to start bot duel: " + e.getMessage());
            return false;
        }
    }

    public UUID getBotTarget(UUID botUuid) {
        return botTargets.get(botUuid);
    }

    public Match getBotMatch(UUID botUuid) {
        return activeBotMatches.get(botUuid);
    }

    public PendingBotDuel getActiveDuel(UUID botUuid) {
        return activeBotDuels.get(botUuid);
    }

    public boolean isBotMatch(Match match) {
        return match != null && activeBotMatches.containsValue(match);
    }

    public void cleanupBotMatch(UUID botUuid) {
        activeBotMatches.remove(botUuid);
        activeBotDuels.remove(botUuid);
        botTargets.remove(botUuid);
    }

    public Iterable<UUID> getActiveBots() {
        return activeBotMatches.keySet();
    }

    public void startPendingCleanupTask(JavaPlugin plugin) {
        if (pendingCleanupTask != null) {
            return;
        }

        pendingCleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::cleanupExpiredPendingDuels, 20L, 20L);
    }

    public void stopPendingCleanupTask() {
        if (pendingCleanupTask != null) {
            pendingCleanupTask.cancel();
            pendingCleanupTask = null;
        }
    }

    private void cleanupExpiredPendingDuels() {
        long now = System.currentTimeMillis();

        for (Map.Entry<UUID, PendingBotDuel> entry : pendingBotDuels.entrySet()) {
            PendingBotDuel pendingDuel = entry.getValue();
            if (pendingDuel == null || now - pendingDuel.getCreatedAtMillis() < PENDING_TIMEOUT_MILLIS) {
                continue;
            }

            UUID playerUuid = entry.getKey();
            if (pendingBotDuels.remove(playerUuid, pendingDuel)) {
                Player player = Bukkit.getPlayer(playerUuid);
                if (player != null && player.isOnline()) {
                    player.sendMessage(ChatColor.RED + "Bot duel request timed out. Please try again.");
                }

                MicetPvP.getInstance().getLogger().warning("Expired pending bot duel removed for player "
                        + playerUuid + " token=" + pendingDuel.getRequestToken());
            }
        }
    }

    private String generateRequestToken() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String token;

        do {
            StringBuilder builder = new StringBuilder(REQUEST_TOKEN_LENGTH);
            for (int i = 0; i < REQUEST_TOKEN_LENGTH; i++) {
                builder.append(REQUEST_TOKEN_CHARS.charAt(random.nextInt(REQUEST_TOKEN_CHARS.length())));
            }
            token = builder.toString();
        } while (hasPendingRequestToken(token));

        return token;
    }

    private boolean hasPendingRequestToken(String token) {
        for (PendingBotDuel pendingDuel : pendingBotDuels.values()) {
            if (pendingDuel != null && pendingDuel.getRequestToken().equalsIgnoreCase(token)) {
                return true;
            }
        }

        return false;
    }
}
