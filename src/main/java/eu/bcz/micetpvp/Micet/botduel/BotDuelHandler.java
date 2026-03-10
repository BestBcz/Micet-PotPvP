package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.collect.ImmutableList;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles pending bot duel requests and tracks active bot duels.
 */
public class BotDuelHandler {

    private static final String GRIM_BYPASS_PERMISSION = "grimlegacy.bypass";

    private static final BotDuelHandler instance = new BotDuelHandler();

    /**
     * Maps player UUID to their pending bot duel request (kit type ID).
     */
    private final Map<UUID, String> pendingBotDuels = new ConcurrentHashMap<>();

    /**
     * Maps bot UUID to the match they are participating in.
     */
    private final Map<UUID, Match> activeBotMatches = new ConcurrentHashMap<>();

    /**
     * Maps bot UUID to their target player UUID (for combat AI purposes).
     */
    private final Map<UUID, UUID> botTargets = new ConcurrentHashMap<>();

    /**
     * Tracks temporary anti-cheat bypass attachments for bot players.
     */
    private final Map<UUID, PermissionAttachment> botBypassAttachments = new ConcurrentHashMap<>();

    private BotDuelHandler() {
    }

    public static BotDuelHandler getInstance() {
        return instance;
    }

    /**
     * Register a pending bot duel request.
     * 
     * @param playerUuid The player who requested the duel
     * @param kitTypeId  The kit type ID for the duel
     */
    public void registerPendingDuel(UUID playerUuid, String kitTypeId) {
        pendingBotDuels.put(playerUuid, kitTypeId);
    }

    /**
     * Check if a player has a pending bot duel request.
     */
    public boolean hasPendingDuel(UUID playerUuid) {
        return pendingBotDuels.containsKey(playerUuid);
    }

    /**
     * Get and remove the pending duel kit type for a player.
     * 
     * @return The kit type ID, or null if no pending duel
     */
    public String consumePendingDuel(UUID playerUuid) {
        return pendingBotDuels.remove(playerUuid);
    }

    /**
     * Try to resolve a pending kit type from a bot username.
     *
     * New naming format is: {@code <kitTypeId><randomSuffix>}.
     * We detect bots by checking whether the username starts with any currently
     * pending duel kit id.
     *
     * @return Matched kit type id, or null if no pending kit matches this username
     */
    public String matchPendingKitTypeByBotName(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }

        String normalizedName = username.toLowerCase(Locale.ROOT);

        for (String pendingKit : pendingBotDuels.values()) {
            if (pendingKit == null || pendingKit.isEmpty()) {
                continue;
            }

            if (normalizedName.startsWith(pendingKit.toLowerCase(Locale.ROOT))) {
                return pendingKit;
            }
        }

        return null;
    }

    /**
     * Find a player UUID that is waiting for the given kit type.
     */
    public UUID findPendingPlayerByKitType(String kitTypeId) {
        if (kitTypeId == null) {
            return null;
        }

        for (Map.Entry<UUID, String> entry : pendingBotDuels.entrySet()) {
            if (kitTypeId.equalsIgnoreCase(entry.getValue())) {
                return entry.getKey();
            }
        }

        return null;
    }

    /**
     * Check if a UUID belongs to a bot in an active match.
     */
    public boolean isBotInMatch(UUID uuid) {
        return activeBotMatches.containsKey(uuid);
    }

    /**
     * Give a bot temporary anti-cheat bypass while it is online.
     */
    public void grantAntiCheatBypass(Player bot) {
        if (bot == null) {
            return;
        }

        botBypassAttachments.computeIfAbsent(bot.getUniqueId(), ignored -> {
            PermissionAttachment attachment = bot.addAttachment(MicetPvP.getInstance());
            attachment.setPermission(GRIM_BYPASS_PERMISSION, true);
            return attachment;
        });
    }

    /**
     * Remove the temporary anti-cheat bypass from a bot when it leaves.
     */
    public void revokeAntiCheatBypass(Player player) {
        if (player == null) {
            return;
        }

        PermissionAttachment attachment = botBypassAttachments.remove(player.getUniqueId());
        if (attachment != null) {
            player.removeAttachment(attachment);
        }
    }

    /**
     * Clear all temporary anti-cheat bypass attachments, typically on shutdown.
     */
    public void revokeAllAntiCheatBypasses() {
        for (Map.Entry<UUID, PermissionAttachment> entry : botBypassAttachments.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) {
                player.removeAttachment(entry.getValue());
            }
        }
        botBypassAttachments.clear();
    }

    /**
     * Start a match between a player and a bot.
     * 
     * @param player    The human player
     * @param bot       The bot player
     * @param kitTypeId The kit type for the match
     * @return true if match started successfully
     */
    public boolean startBotMatch(Player player, Player bot, String kitTypeId) {
        KitType kitType = KitType.byId(kitTypeId);
        if (kitType == null) {
            player.sendMessage("§cInvalid kit type: " + kitTypeId);
            return false;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        // Create teams
        MatchTeam playerTeam = new MatchTeam(player.getUniqueId());
        MatchTeam botTeam = new MatchTeam(bot.getUniqueId());

        try {
            // Start the match (unranked, no rematches for bot duels)
            Match match = matchHandler.startMatch(
                    ImmutableList.of(playerTeam, botTeam),
                    kitType,
                    false, // not ranked
                    false // no rematches
            );

            if (match != null) {
                activeBotMatches.put(bot.getUniqueId(), match);
                botTargets.put(bot.getUniqueId(), player.getUniqueId());
                return true;
            } else {
                player.sendMessage("§cFailed to start bot duel. No arenas available.");
                return false;
            }
        } catch (IllegalArgumentException e) {
            player.sendMessage("§cFailed to start bot duel: " + e.getMessage());
            return false;
        }
    }

    /**
     * Get the target player UUID for a bot.
     */
    public UUID getBotTarget(UUID botUuid) {
        return botTargets.get(botUuid);
    }

    /**
     * Get the match a bot is participating in.
     */
    public Match getBotMatch(UUID botUuid) {
        return activeBotMatches.get(botUuid);
    }

    /**
     * Clean up when a bot match ends.
     */
    public void cleanupBotMatch(UUID botUuid) {
        activeBotMatches.remove(botUuid);
        botTargets.remove(botUuid);
    }

    /**
     * Get all active bot UUIDs.
     */
    public Iterable<UUID> getActiveBots() {
        return activeBotMatches.keySet();
    }
}
