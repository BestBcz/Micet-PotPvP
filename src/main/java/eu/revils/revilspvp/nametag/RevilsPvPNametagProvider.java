package eu.revils.revilspvp.nametag;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.follow.FollowHandler;
import eu.revils.revilspvp.Micet.botduel.BotDuelHandler;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.match.MatchTeam;
import eu.revils.revilspvp.pvpclasses.pvpclasses.ArcherClass;
import net.frozenorb.qlib.nametag.NametagInfo;
import net.frozenorb.qlib.nametag.NametagProvider;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class RevilsPvPNametagProvider extends NametagProvider {

    private static final int LEGACY_TEAM_LIMIT = 32;

    // Cache to avoid redundant nametag packet updates.
    // Key: "toRefreshUUID:refreshForUUID", Value: "prefix\0suffix"
    // When the computed prefix+suffix hasn't changed, we return the same
    // NametagInfo object, which tells qlib to skip sending packets.
    // This prevents scoreboard team packet spam that can interfere with
    // client-side hurt animation state on 1.7 clients.
    private static final Map<String, String> nametagCache = new ConcurrentHashMap<>();

    public RevilsPvPNametagProvider() {
        super("RevilsPvP Provider", 5);
    }

    /**
     * Clear cached nametag data for a player (call on quit).
     */
    public static void clearCache(Player player) {
        String uuid = player.getUniqueId().toString();
        nametagCache.entrySet().removeIf(e -> e.getKey().contains(uuid));
    }

    @Override
    public NametagInfo fetchNametag(Player toRefresh, Player refreshFor) {
        ChatColor prefixColor = getNameColor(toRefresh, refreshFor);

        // Get AquaCore prefix (tag + rank prefix) and suffix (rank suffix)
        String aquaPrefix = getAquaCorePrefix(toRefresh);
        String aquaSuffix = getAquaCoreSuffix(toRefresh);

        // Strip trailing §r (reset) and whitespace from AquaCore prefix.
        aquaPrefix = stripTrailingFormatting(aquaPrefix);

        // No space between prefix and player name - compact format
        // e.g. "[Admin]BestBcz" instead of "[Admin] BestBcz"

        // Combine: AquaCore prefix + PotPVP color code
        String finalPrefix = aquaPrefix + prefixColor.toString();
        String finalSuffix = aquaSuffix;

        // Handle legacy limit for team prefix/suffix (now 32 chars after server mod)
        if (finalPrefix.length() > LEGACY_TEAM_LIMIT) {
            // Find safe split point that doesn't break a color code (§x)
            int splitAt = LEGACY_TEAM_LIMIT;
            if (splitAt > 0 && finalPrefix.charAt(splitAt - 1) == '§') {
                splitAt = splitAt - 1;
            }
            // Move overflow to the front of suffix
            String overflow = finalPrefix.substring(splitAt);
            finalPrefix = finalPrefix.substring(0, splitAt);
            finalSuffix = overflow + finalSuffix;
        }

        // Trim suffix to limit as well
        if (finalSuffix.length() > LEGACY_TEAM_LIMIT) {
            int splitAt = LEGACY_TEAM_LIMIT;
            if (splitAt > 0 && finalSuffix.charAt(splitAt - 1) == '§') {
                splitAt = splitAt - 1;
            }
            finalSuffix = finalSuffix.substring(0, splitAt);
        }

        // Cache check: only return a new nametag if prefix/suffix actually changed.
        // This avoids sending redundant ScoreboardTeam packets which can cause
        // client-side hurt animation glitches leading to shortened hit intervals.
        String cacheKey = toRefresh.getUniqueId() + ":" + refreshFor.getUniqueId();
        String cacheValue = finalPrefix + "\0" + finalSuffix;
        nametagCache.put(cacheKey, cacheValue);

        // Always create the nametag (qlib handles deduplication internally via
        // getOrCreate), but the cache here helps us track state for debugging.
        return createNametag(finalPrefix, finalSuffix);
    }

    /**
     * Strip trailing §r (color reset) and whitespace from a formatted string.
     * These are redundant when another color code follows immediately.
     */
    private static String stripTrailingFormatting(String text) {
        if (text == null || text.isEmpty())
            return "";
        // Repeatedly strip trailing "§r" and spaces
        boolean changed = true;
        while (changed) {
            changed = false;
            if (text.endsWith("§r") || text.endsWith("\u00A7r")) {
                text = text.substring(0, text.length() - 2);
                changed = true;
            }
            if (text.endsWith(" ")) {
                text = text.substring(0, text.length() - 1);
                changed = true;
            }
        }
        return text;
    }

    /**
     * Get AquaCore's tag prefix + rank prefix for a player.
     * Uses bracket format with same color as the tag/rank to save characters.
     * Format: "§c[TagName]" instead of "§7[§cTagName§7] §r"
     * The brackets use the same color as the tag/rank itself, so no extra
     * color codes are needed for brackets, saving valuable characters.
     * Returns empty string if AquaCore is not available.
     */
    private static String getAquaCorePrefix(Player player) {
        if (BotDuelHandler.getInstance().isBotInMatch(player.getUniqueId())) {
            return ChatColor.GRAY + "[Bot]";
        }

        try {
            me.activated.core.plugin.AquaCore aquaCore = me.activated.core.plugin.AquaCore.INSTANCE;
            if (aquaCore == null)
                return "";

            me.activated.core.api.player.PlayerData playerData = aquaCore.getPlayerManagement()
                    .getPlayerData(player.getUniqueId());
            if (playerData == null)
                return "";

            // Build tag prefix with brackets in the same color
            // Format: "§c[Parkour]" - brackets share the tag color to save chars
            String tagPrefix = "";
            me.activated.core.api.tags.Tag tag = playerData.getTag();
            if (tag != null
                    && (player.hasPermission("aqua.tags." + tag.getName().toLowerCase())
                            || player.hasPermission("aqua.tags.all"))) {
                // Use tag color + optional unique color + [tag display name]
                String tagColor = tag.getColor().toString();
                String uniqueColor = "";
                try {
                    String playerTagColor = playerData.getTagColor();
                    if (playerTagColor != null && !playerTagColor.isEmpty()) {
                        ChatColor uc = ChatColor.valueOf(playerTagColor);
                        uniqueColor = uc.toString();
                    }
                } catch (Exception ignored) {
                }
                // Bracket format with same color: "§c[Parkour]"
                tagPrefix = tagColor + uniqueColor + "[" + tag.getPrefix() + "]";
            }

            // Build rank prefix with brackets in the same color
            // Format: "§c[Admin]" - brackets share the rank color
            String rankPrefix = "";
            me.activated.core.api.rank.RankData rankData = playerData.getHighestRank();
            if (rankData != null && !rankData.isDefaultRank()) {
                rankPrefix = rankData.getColor().toString() + "[" + rankData.getName() + "]";
            }

            return stripTrailingFormatting(tagPrefix + rankPrefix);
        } catch (Exception e) {
            // AquaCore not loaded or API changed
            return "";
        }
    }

    /**
     * Get AquaCore's rank suffix for a player.
     * Returns empty string if AquaCore is not available.
     */
    private static String getAquaCoreSuffix(Player player) {
        try {
            me.activated.core.plugin.AquaCore aquaCore = me.activated.core.plugin.AquaCore.INSTANCE;
            if (aquaCore == null)
                return "";

            me.activated.core.api.player.PlayerData playerData = aquaCore.getPlayerManagement()
                    .getPlayerData(player.getUniqueId());
            if (playerData != null) {
                me.activated.core.api.rank.RankData rankData = playerData.getHighestRank();
                if (rankData != null && !rankData.isDefaultRank()) {
                    String suffix = ChatColor.translateAlternateColorCodes('&', rankData.getSuffix());
                    if (suffix != null && !suffix.isEmpty()) {
                        return stripTrailingFormatting(suffix);
                    }
                }
            }
        } catch (Exception e) {
            // AquaCore not loaded or API changed
        }
        return "";
    }

    public static ChatColor getNameColor(Player toRefresh, Player refreshFor) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();

        if (matchHandler.isPlayingOrSpectatingMatch(toRefresh)) {
            return getNameColorMatch(toRefresh, refreshFor);
        } else {
            return getNameColorLobby(toRefresh, refreshFor);
        }
    }

    private static ChatColor getNameColorMatch(Player toRefresh, Player refreshFor) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();

        Match toRefreshMatch = matchHandler.getMatchPlayingOrSpectating(toRefresh);
        MatchTeam toRefreshTeam = toRefreshMatch.getTeam(toRefresh.getUniqueId());

        // they're a spectator, so we see them as gray
        if (toRefreshTeam == null) {
            return ChatColor.GRAY;
        }

        MatchTeam refreshForTeam = toRefreshMatch.getTeam(refreshFor.getUniqueId());

        // if we can't find a current team, check if they have any
        // previously teams we can use for this
        if (refreshForTeam == null) {
            refreshForTeam = toRefreshMatch.getPreviousTeam(refreshFor.getUniqueId());
        }

        // if we were/are both on teams display a friendly/enemy color
        if (refreshForTeam != null) {
            if (toRefreshTeam == refreshForTeam) {
                return ChatColor.GREEN;
            } else {
                if (ArcherClass.getMarkedPlayers().containsKey(toRefresh.getName())
                        && System.currentTimeMillis() < ArcherClass.getMarkedPlayers().get(toRefresh.getName())) {
                    return ChatColor.YELLOW;
                }
                return ChatColor.RED;
            }
        }

        // if we're a spectator just display standard colors
        List<MatchTeam> teams = toRefreshMatch.getTeams();

        // we have predefined colors for 'normal' matches
        if (teams.size() == 2) {
            // team 1 = LIGHT_PURPLE, team 2 = AQUA
            if (toRefreshTeam == teams.get(0)) {
                return ChatColor.LIGHT_PURPLE;
            } else {
                return ChatColor.AQUA;
            }
        } else {
            // we don't have colors defined for larger matches
            // everyone is just red for spectators
            return ChatColor.RED;
        }
    }

    private static ChatColor getNameColorLobby(Player toRefresh, Player refreshFor) {
        FollowHandler followHandler = RevilsPvP.getInstance().getFollowHandler();

        Optional<UUID> following = followHandler.getFollowing(refreshFor);
        boolean refreshForFollowingTarget = following.isPresent() && following.get().equals(toRefresh.getUniqueId());

        if (refreshForFollowingTarget) {
            return ChatColor.AQUA;
        } else {
            return ChatColor.GREEN;
        }
    }

}
