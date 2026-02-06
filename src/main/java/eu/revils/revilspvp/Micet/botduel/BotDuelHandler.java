package eu.revils.revilspvp.Micet.botduel;

import com.google.common.collect.ImmutableList;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.match.MatchTeam;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.hylist.profile.KnockbackProfile;
import org.spigotmc.SpigotConfig;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;

/**
 * Handles pending bot duel requests and tracks active bot duels.
 */
public class BotDuelHandler {

    @Getter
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

    private BotDuelHandler() {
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
     * Check if a username belongs to a bot.
     */
    public boolean isBot(String username) {
        return username != null && username.startsWith("Bot_");
    }

    /**
     * Check if a UUID belongs to a bot in an active match.
     */
    public boolean isBotInMatch(UUID uuid) {
        return activeBotMatches.containsKey(uuid);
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

        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();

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
                sendKnockbackProfile(bot, kitType.getKnockbackProfile());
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

    /**
     * Sends the knockback profile to the bot via plugin message.
     */
    private void sendKnockbackProfile(Player bot, String profileName) {
        KnockbackProfile profile = null;
        if (profileName != null && !profileName.isEmpty()) {
            profile = SpigotConfig.knockbackManager.getProfileByName(profileName);
        }

        if (profile == null) {
            profile = SpigotConfig.knockbackManager.getGlobalProfile();
        }

        if (profile == null)
            return;

        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF("BotKnockback");
        out.writeUTF(profile.getName());
        out.writeDouble(profile.getFriction());
        out.writeDouble(profile.getHorizontal());
        out.writeDouble(profile.getVertical());
        out.writeDouble(profile.getVerticalLimit());
        out.writeDouble(profile.getExtraHorizontal());
        out.writeDouble(profile.getExtraVertical());
        out.writeDouble(profile.getRecoilMultiplier());

        bot.sendPluginMessage(RevilsPvP.getInstance(), "MineralBot", out.toByteArray());
    }
}
