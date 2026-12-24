package eu.bcz.micetpvp.nametag;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.pvpclasses.pvpclasses.ArcherClass;
import eu.bcz.micetpvp.queue.QueueHandler;
import net.frozenorb.qlib.nametag.NametagInfo;
import net.frozenorb.qlib.nametag.NametagProvider;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class MicetPvPNametagProvider extends NametagProvider {

    private static final int LEGACY_TEAM_LIMIT = 32;

    public MicetPvPNametagProvider() {
        super("MicetPvP Provider", 5);
    }

    @Override
    public NametagInfo fetchNametag(Player toRefresh, Player refreshFor) {
        String prefixStyle = getNameColorStyle(toRefresh, refreshFor);

        // Get AquaCore prefix (equipped nametag prefix) and suffix (equipped nametag suffix + rank suffix)
        String aquaPrefix = getAquaCorePrefix(toRefresh);
        String aquaSuffix = getAquaCoreSuffix(toRefresh);
        String queueSuffix = getQueueSuffix(toRefresh);

        // Strip trailing §r (reset) and whitespace from AquaCore prefix.
        aquaPrefix = stripTrailingFormatting(aquaPrefix);

        // No space between prefix and player name - compact format
        // e.g. "[Admin]BestBcz" instead of "[Admin] BestBcz"
        // While queued, temporarily hide AquaCore's nametag suffix so combined suffixes
        // never overflow legacy client team suffix limits and disconnect players.
        String effectiveSuffix = selectSuffix(aquaSuffix, queueSuffix);
        String[] formatted = formatPrefixAndSuffix(aquaPrefix, prefixStyle, effectiveSuffix);
        return createNametag(formatted[0], formatted[1]);
    }

    static String selectSuffix(String aquaSuffix, String queueSuffix) {
        if (queueSuffix != null && !queueSuffix.isEmpty()) {
            return queueSuffix;
        }
        return aquaSuffix == null ? "" : aquaSuffix;
    }

    static String[] formatPrefixAndSuffix(String aquaPrefix, String prefixStyle, String baseSuffix) {
        String safePrefix = aquaPrefix == null ? "" : aquaPrefix;
        String safeStyle = prefixStyle == null ? "" : prefixStyle;
        String finalSuffix = baseSuffix == null ? "" : baseSuffix;
        String finalPrefix;

        // Handle legacy limit for team prefix/suffix (now 32 chars after server mod),
        // keeping the name color/format style intact at the end of finalPrefix.
        if (safePrefix.length() + safeStyle.length() > LEGACY_TEAM_LIMIT) {
            int maxAquaPrefix = Math.max(0, LEGACY_TEAM_LIMIT - safeStyle.length());
            int splitAt = Math.min(safePrefix.length(), maxAquaPrefix);
            if (splitAt > 0 && safePrefix.charAt(splitAt - 1) == '§') {
                splitAt--;
            }
            String overflow = safePrefix.substring(splitAt);
            finalPrefix = safePrefix.substring(0, splitAt) + safeStyle;
            if (finalPrefix.length() > LEGACY_TEAM_LIMIT) {
                int styleSplit = LEGACY_TEAM_LIMIT;
                if (styleSplit > 0 && finalPrefix.charAt(styleSplit - 1) == '§') {
                    styleSplit--;
                }
                finalPrefix = finalPrefix.substring(0, styleSplit);
            }
            finalSuffix = overflow + finalSuffix;
        } else {
            finalPrefix = safePrefix + safeStyle;
        }

        // Trim suffix to limit as well
        if (finalSuffix.length() > LEGACY_TEAM_LIMIT) {
            int splitAt = LEGACY_TEAM_LIMIT;
            if (splitAt > 0 && finalSuffix.charAt(splitAt - 1) == '§') {
                splitAt--;
            }
            finalSuffix = finalSuffix.substring(0, splitAt);
        }

        return new String[]{finalPrefix, finalSuffix};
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
     * Get AquaCore's nametag prefix for a player.
     * Uses the new multi-nametag system - iterates through equippedNameTags.
     * Rank prefix is no longer added separately (use rank category tags instead).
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

            // Use the new nametag prefix system
            String nameTagPrefix = aquaCore.getTagManagement().getNameTagPrefix(player);

            return stripTrailingFormatting(nameTagPrefix);
        } catch (Exception e) {
            // AquaCore not loaded or API changed
            return "";
        }
    }

    /**
     * Get AquaCore's nametag suffix for a player (equipped nametag suffix + rank suffix).
     * Returns empty string if AquaCore is not available.
     */
    static String getAquaCoreSuffix(Player player) {
        if (BotDuelHandler.getInstance().isBotInMatch(player.getUniqueId())) {
            return "";
        }

        StringBuilder result = new StringBuilder();
        try {
            me.activated.core.plugin.AquaCore aquaCore = me.activated.core.plugin.AquaCore.INSTANCE;
            if (aquaCore == null || aquaCore.getPlayerManagement() == null)
                return "";

            me.activated.core.api.player.PlayerData playerData = aquaCore.getPlayerManagement()
                    .getPlayerData(player.getUniqueId());
            if (playerData == null)
                return "";

            if (aquaCore.getTagManagement() != null) {
                try {
                    String nameTagSuffix = aquaCore.getTagManagement().getNameTagSuffix(player);
                    String cleanTagSuffix = stripTrailingFormatting(nameTagSuffix);
                    if (!cleanTagSuffix.isEmpty()) {
                        result.append(cleanTagSuffix);
                    }
                } catch (RuntimeException | LinkageError unavailable) {
                    // Older AquaCore build without getNameTagSuffix; fall back to rank suffix only.
                }
            }

            me.activated.core.api.rank.RankData rankData = playerData.getHighestRank();
            if (rankData != null && !rankData.isDefaultRank()) {
                String suffix = rankData.getSuffix();
                if (suffix != null && !suffix.isEmpty()) {
                    String cleanRankSuffix = stripTrailingFormatting(
                            ChatColor.translateAlternateColorCodes('&', suffix));
                    if (!cleanRankSuffix.isEmpty()) {
                        result.append(cleanRankSuffix);
                    }
                }
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // AquaCore not loaded or API changed
        }
        return result.toString();
    }

    private static String getQueueSuffix(Player player) {
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();

        if (queueHandler == null) {
            return "";
        }

        return queueHandler.getQueueSuffix(player);
    }

    public static ChatColor getNameColor(Player toRefresh, Player refreshFor) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (matchHandler.isPlayingOrSpectatingMatch(toRefresh)) {
            return getNameColorMatch(toRefresh, refreshFor);
        } else {
            return getNameColorLobby(toRefresh, refreshFor);
        }
    }

    static String getNameColorStyle(Player toRefresh, Player refreshFor) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (matchHandler.isPlayingOrSpectatingMatch(toRefresh)) {
            return getNameColorMatch(toRefresh, refreshFor).toString();
        }
        EventSession activeEvent = getActiveEventSession(toRefresh);
        if (activeEvent != null) {
            String modeColor = activeEvent.getMode() == null
                    ? ""
                    : activeEvent.getMode().getNameTagColor(activeEvent, toRefresh, refreshFor);
            if (modeColor != null && !modeColor.isEmpty()) {
                return modeColor;
            }
            return getNameColorLobby(toRefresh, refreshFor).toString();
        }
        return resolveLobbyNameStyle(
                isFollowingTarget(toRefresh, refreshFor),
                getAquaCoreCustomNameColor(toRefresh));
    }

    static String resolveLobbyNameStyle(boolean refreshForFollowingTarget, String customNameColor) {
        if (refreshForFollowingTarget) {
            return ChatColor.AQUA.toString();
        }
        if (customNameColor != null && !customNameColor.isEmpty()) {
            return customNameColor;
        }
        return ChatColor.GREEN.toString();
    }

    private static EventSession getActiveEventSession(Player player) {
        MicetPvP plugin = MicetPvP.getInstance();
        EventManager eventManager = plugin == null ? null : plugin.getEventManager();
        if (eventManager == null) {
            return null;
        }
        EventSession session = eventManager.getSession(player);
        return session != null && session.isOccupyingArena() ? session : null;
    }

    private static String getAquaCoreCustomNameColor(Player player) {
        UUID uuid = player.getUniqueId();
        if (BotDuelHandler.getInstance().isBotInMatch(uuid) || BotStoragePolicy.isBot(uuid)) {
            return null;
        }
        try {
            me.activated.core.plugin.AquaCore aquaCore = me.activated.core.plugin.AquaCore.INSTANCE;
            if (aquaCore == null || aquaCore.getPlayerManagement() == null) {
                return null;
            }
            me.activated.core.api.player.PlayerData playerData = aquaCore.getPlayerManagement().getPlayerData(uuid);
            if (playerData == null) {
                return null;
            }
            return playerData.getCustomNameColor(player);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static ChatColor getNameColorMatch(Player toRefresh, Player refreshFor) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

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
        return isFollowingTarget(toRefresh, refreshFor) ? ChatColor.AQUA : ChatColor.GREEN;
    }

    private static boolean isFollowingTarget(Player toRefresh, Player refreshFor) {
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        if (followHandler == null || refreshFor == null) {
            return false;
        }

        Optional<UUID> following = followHandler.getFollowing(refreshFor);
        return following.isPresent() && following.get().equals(toRefresh.getUniqueId());
    }

}
