package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class BotDuelHandler {

    private static final String FF_BYPASS_PERMISSION = "fairfight.bypass";
    private static final String VERUS_BYPASS_PERMISSION = "verus.bypass";
    private static final String HAWK_BYPASS_RESYNC_PERMISSION = "hawk.bypassresync";
    private static final String VERUS_FAKE_METADATA = "fake";
    private static final String REQUEST_TOKEN_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int REQUEST_TOKEN_LENGTH = 6;
    private static final String BOT_USERNAME_PREFIX = "_";
    private static final int LEGACY_REQUEST_TOKEN_LENGTH = 4;
    private static final int MAX_MINECRAFT_USERNAME_LENGTH = 16;
    private static final long PENDING_TIMEOUT_MILLIS = 45_000L;
    /** Minimum time between two voluntary target switches to avoid per-tick oscillation. */
    private static final long TARGET_SWITCH_COOLDOWN_MILLIS = 650L;
    /**
     * Equivalent to adding roughly five blocks of squared distance for every
     * nearby teammate already covering a target. This normally spreads bots
     * across players, while still allowing focus fire when alternatives are far.
     */
    private static final double TARGET_ENGAGEMENT_PENALTY = 25.0D;
    private static final double TARGET_DISTANT_ENGAGEMENT_PENALTY = 8.0D;
    private static final double TARGET_STICKINESS_BONUS = 2.25D;
    private static final double TARGET_SWITCH_MARGIN = 1.0D;
    private static final double NEARBY_ENGAGEMENT_DISTANCE_SQUARED = 36.0D;

    private static final BotDuelHandler instance = new BotDuelHandler();

    /** Concurrent one-bot requests, keyed by their globally unique request token. */
    private final Map<String, PendingBotDuel> pendingBotDuels = new ConcurrentHashMap<>();
    /** Whole match bootstrap, including bots which have already joined. */
    private final Map<UUID, PendingBotMatch> pendingBotMatches = new ConcurrentHashMap<>();
    /** Connected pre-match bot -> pending match owner. */
    private final Map<UUID, UUID> pendingBotOwners = new ConcurrentHashMap<>();

    private final Map<UUID, Match> activeBotMatches = new ConcurrentHashMap<>();
    private final Map<UUID, PendingBotDuel> activeBotDuels = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> activeBotRequeueAllowed = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> botTargets = new ConcurrentHashMap<>();
    private final Map<UUID, Long> botTargetSwitchTimes = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> botBypassAttachments = new ConcurrentHashMap<>();
    private BukkitTask pendingCleanupTask;

    private BotDuelHandler() {
    }

    public static BotDuelHandler getInstance() {
        return instance;
    }

    private PendingBotDuel registerPendingDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty,
            int latencyMillis, java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        PendingBotDuel pendingDuel = new PendingBotDuel(
                playerUuid,
                kitTypeId,
                difficulty,
                latencyMillis,
                generateRequestToken(), range, kbSelection, mode
        );
        pendingBotDuels.put(pendingDuel.getRequestToken(), pendingDuel);
        return pendingDuel;
    }

    public boolean hasPendingParticipant(UUID uuid, UUID allowedOwner) {
        for (PendingBotMatch pending : pendingBotMatches.values())
            if (!pending.getOwnerUuid().equals(allowedOwner) && pending.containsParticipant(uuid)) return true;
        return !uuid.equals(allowedOwner) && hasPendingDuel(uuid);
    }

    public PendingBotMatch requestPartyReplay(Player owner, KitType kit, eu.bcz.micetpvp.match.MatchContext context) {
        return requestBotMatch(owner, context.getHumanTeams(), context.getBotTeamIndex(), context.getBotCount(),
                kit, context.getDifficulty(), context.getLatencyMillis(),
                context.getKind() == eu.bcz.micetpvp.match.MatchKind.PARTY_BOT_FIGHT, false, "Party Replay", context);
    }

    public boolean hasPendingDuel(UUID playerUuid) {
        return findPendingDuel(playerUuid) != null || pendingBotMatches.containsKey(playerUuid);
    }

    public PendingBotDuel getPendingDuel(UUID playerUuid) {
        return findPendingDuel(playerUuid);
    }

    public PendingBotDuel consumePendingDuel(UUID playerUuid) {
        PendingBotDuel pendingDuel = findPendingDuel(playerUuid);
        return pendingDuel == null ? null : consumePendingDuel(playerUuid, pendingDuel.getRequestToken());
    }

    public PendingBotDuel consumePendingDuel(UUID playerUuid, String requestToken) {
        if (playerUuid == null || requestToken == null) {
            return null;
        }

        PendingBotDuel pendingDuel = pendingBotDuels.get(requestToken);
        if (pendingDuel == null || !playerUuid.equals(pendingDuel.getPlayerUuid())) {
            return null;
        }
        return pendingBotDuels.remove(requestToken, pendingDuel) ? pendingDuel : null;
    }

    public boolean isPendingDuel(PendingBotDuel pendingDuel) {
        return pendingDuel != null
                && pendingBotDuels.get(pendingDuel.getRequestToken()) == pendingDuel;
    }

    private PendingBotDuel findPendingDuel(UUID playerUuid) {
        if (playerUuid == null) {
            return null;
        }
        for (PendingBotDuel pendingDuel : pendingBotDuels.values()) {
            if (pendingDuel != null && playerUuid.equals(pendingDuel.getPlayerUuid())) {
                return pendingDuel;
            }
        }
        return null;
    }

    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty) {
        return requestBotDuel(player, kitType, difficulty, 0);
    }

    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty,
            int latencyMillis) {
        return requestBotDuel(player, kitType, difficulty, latencyMillis, null);
    }
    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty,
            int latencyMillis, java.util.Set<String> range) {
        return requestBotDuel(player, kitType, difficulty, latencyMillis, range, null);
    }
    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty,
            int latencyMillis, java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return requestBotDuel(player, kitType, difficulty, latencyMillis, range, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    public PendingBotDuel requestBotDuel(Player player, KitType kitType, BotDifficulty difficulty,
            int latencyMillis, java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (player == null) {
            return null;
        }

        List<Collection<UUID>> teams = new ArrayList<>();
        teams.add(Collections.singleton(player.getUniqueId()));
        teams.add(Collections.<UUID>emptySet());

        PendingBotMatch pendingMatch = requestBotMatch(
                player,
                teams,
                1,
                1,
                kitType,
                difficulty,
                latencyMillis,
                true,
                true,
                "Bot Duel", new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.BOT_DUEL, teams, difficulty, latencyMillis, 1, 1).withMapRange(range).withKbSelection(kbSelection).withBuildUhcMode(mode)
        );
        return pendingMatch == null ? null : getPendingDuel(player.getUniqueId());
    }

    public PendingBotMatch requestPartyBotFight(Player owner, Collection<UUID> partyMembers, KitType kitType,
            BotDifficulty difficulty, int latencyMillis) {
        return requestPartyBotFight(owner, partyMembers, kitType, difficulty, latencyMillis, null);
    }
    public PendingBotMatch requestPartyBotFight(Player owner, Collection<UUID> partyMembers, KitType kitType,
            BotDifficulty difficulty, int latencyMillis, java.util.Set<String> range) {
        return requestPartyBotFight(owner, partyMembers, kitType, difficulty, latencyMillis, range, null);
    }
    public PendingBotMatch requestPartyBotFight(Player owner, Collection<UUID> partyMembers, KitType kitType,
            BotDifficulty difficulty, int latencyMillis, java.util.Set<String> range,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return requestPartyBotFight(owner, partyMembers, kitType, difficulty, latencyMillis, range, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    public PendingBotMatch requestPartyBotFight(Player owner, Collection<UUID> partyMembers, KitType kitType,
            BotDifficulty difficulty, int latencyMillis, java.util.Set<String> range,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        List<Collection<UUID>> teams = new ArrayList<>();
        teams.add(new ArrayList<>(partyMembers));
        teams.add(Collections.<UUID>emptySet());

        return requestBotMatch(
                owner,
                teams,
                1,
                partyMembers.size(),
                kitType,
                difficulty,
                latencyMillis,
                true,
                false,
                "Party Vs Bot", new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_BOT_FIGHT, teams, difficulty, latencyMillis, partyMembers.size(), 1, MicetPvP.getInstance().getPartyHandler().getParty(owner)).withMapRange(range).withKbSelection(kbSelection).withBuildUhcMode(mode)
        );
    }

    public PendingBotMatch requestSplitBotBalance(Player owner, Collection<UUID> teamOne,
            Collection<UUID> teamTwo, int botTeamIndex, KitType kitType) {
        return requestSplitBotBalance(owner, teamOne, teamTwo, botTeamIndex, kitType, null);
    }
    public PendingBotMatch requestSplitBotBalance(Player owner, Collection<UUID> teamOne,
            Collection<UUID> teamTwo, int botTeamIndex, KitType kitType,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return requestSplitBotBalance(owner, teamOne, teamTwo, botTeamIndex, kitType, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    public PendingBotMatch requestSplitBotBalance(Player owner, Collection<UUID> teamOne,
            Collection<UUID> teamTwo, int botTeamIndex, KitType kitType,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        List<Collection<UUID>> teams = new ArrayList<>();
        teams.add(new ArrayList<>(teamOne));
        teams.add(new ArrayList<>(teamTwo));

        return requestBotMatch(
                owner,
                teams,
                botTeamIndex,
                1,
                kitType,
                BotDifficulty.NORMAL,
                0,
                false,
                false,
                "Balanced Split Match", new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_TEAM_SPLIT_WITH_BOT, teams, BotDifficulty.NORMAL, 0, 1, botTeamIndex, MicetPvP.getInstance().getPartyHandler().getParty(owner)).withKbSelection(kbSelection).withBuildUhcMode(mode)
        );
    }

    private PendingBotMatch requestBotMatch(Player owner, List<? extends Collection<UUID>> teams,
            int botTeamIndex, int botCount, KitType kitType, BotDifficulty difficulty, int latencyMillis,
            boolean requireBotDuelEnabled, boolean requeueAllowed, String displayName, eu.bcz.micetpvp.match.MatchContext context) {
        if (owner == null || !owner.isOnline()) {
            return null;
        }
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kitType, context.getKbSelection(), owner)) return null;

        if (kitType == null || difficulty == null || teams.size() < 2
                || botTeamIndex < 0 || botTeamIndex >= teams.size() || botCount < 1) {
            owner.sendMessage(ChatColor.RED + "Invalid bot match request.");
            return null;
        }

        if (requireBotDuelEnabled && (!kitType.isBotDuelEnabled() || kitType.isHidden())) {
            owner.sendMessage(ChatColor.RED + "This kit is currently disabled for bot matches.");
            return null;
        }

        if (latencyMillis < 0 || latencyMillis > 1000) {
            owner.sendMessage(ChatColor.RED + "Bot latency must be 0–1000ms.");
            return null;
        }

        if (hasPendingDuel(owner.getUniqueId())) {
            owner.sendMessage(ChatColor.RED + "You already have a pending bot match request. Please wait...");
            return null;
        }

        if (context.isPartyReplayable() && !eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().validate(context, owner, null))
            return null;
        if (!ownerReady(owner, context)) return null;
        int totalSize = botCount + teams.stream().mapToInt(Collection::size).sum();
        if (!eu.bcz.micetpvp.preference.PreferenceFlow.validateRange(owner, kitType, totalSize, context.getMapRange())) return null;
        if (context.getMapRange() != null && java.util.Collections.disjoint(context.getMapRange(),
                eu.bcz.micetpvp.preference.PreferenceFlow.available(kitType, totalSize))) {
            owner.sendMessage(ChatColor.RED + "所选地图范围已失效，请重新选择地图。"); return null;
        }
        PendingBotMatch pendingMatch = new PendingBotMatch(
                owner.getUniqueId(),
                kitType.getId(),
                difficulty,
                latencyMillis,
                teams,
                botTeamIndex,
                botCount,
                requeueAllowed,
                displayName
        );

        pendingMatch.setContext(context);
        if (pendingBotMatches.putIfAbsent(owner.getUniqueId(), pendingMatch) != null) {
            owner.sendMessage(ChatColor.RED + "You already have a pending bot match request. Please wait...");
            return null;
        }

        owner.sendMessage(ChatColor.AQUA + "Requesting " + ChatColor.WHITE + displayName + ChatColor.AQUA
                + " (" + ChatColor.WHITE + ChatColor.stripColor(kitType.getDisplayName())
                + ChatColor.GRAY + ", " + difficulty.getFormattedName()
                + ChatColor.GRAY + ", " + ChatColor.WHITE + latencyMillis + "ms" + ChatColor.AQUA + ")...");
        if (context.getKbSelection() != null)
            owner.sendMessage(ChatColor.GRAY + "KB: " + context.getKbSelection().getDisplayName());
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType))
            owner.sendMessage(ChatColor.GRAY + "玩法: " + context.getBuildUhcMode().getDisplayName());

        if (requestMissingBots(pendingMatch) < 1) {
            abortPendingBotMatch(owner.getUniqueId(), ChatColor.RED + "Failed to send bot match request.");
            return null;
        }
        return pendingMatch;
    }

    private int requestMissingBots(PendingBotMatch pendingMatch) {
        if (pendingMatch == null || pendingMatch.isComplete()
                || pendingBotMatches.get(pendingMatch.getOwnerUuid()) != pendingMatch) {
            return 0;
        }

        Player owner = Bukkit.getPlayer(pendingMatch.getOwnerUuid());
        if (owner == null || !owner.isOnline()) {
            abortPendingBotMatch(pendingMatch.getOwnerUuid(), null);
            return 0;
        }

        int missingCount = pendingMatch.getMissingRequestCount();
        int requestedCount = 0;
        for (int index = 0; index < missingCount; index++) {
            PendingBotDuel pendingDuel = registerPendingDuel(
                    pendingMatch.getOwnerUuid(),
                    pendingMatch.getKitTypeId(),
                    pendingMatch.getDifficulty(),
                    pendingMatch.getLatencyMillis(), pendingMatch.getContext().getMapRange(),
                    pendingMatch.getContext().getKbSelection(), pendingMatch.getContext().getBuildUhcMode()
            );
            if (!pendingMatch.addOutstandingRequest(pendingDuel)) {
                pendingBotDuels.remove(pendingDuel.getRequestToken(), pendingDuel);
                continue;
            }

            try {
                ByteArrayDataOutput out = ByteStreams.newDataOutput();
                out.writeUTF("BotDuel");
                out.writeUTF(owner.getUniqueId().toString());
                out.writeUTF(MicetPvP.getInstance().getRemoteServerName());
                out.writeUTF(pendingMatch.getKitTypeId());
                out.writeUTF(pendingMatch.getDifficulty().getId());
                out.writeUTF(pendingDuel.getRequestToken());
                out.writeInt(pendingMatch.getLatencyMillis());

                owner.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
                requestedCount++;
            } catch (Exception e) {
                pendingMatch.removeOutstandingRequest(pendingDuel);
                pendingBotDuels.remove(pendingDuel.getRequestToken(), pendingDuel);
                e.printStackTrace();
            }
        }

        if (requestedCount > 0) {
            owner.sendMessage(ChatColor.GRAY + "Requesting " + ChatColor.WHITE + requestedCount
                    + ChatColor.GRAY + (requestedCount == 1 ? " bot" : " bots") + ChatColor.GRAY + " in parallel...");
        }
        return requestedCount;
    }

    public PendingBotMatch acceptConnectedBot(Player bot, PendingBotDuel pendingDuel) {
        if (bot == null || pendingDuel == null) {
            return null;
        }

        PendingBotMatch pendingMatch = pendingBotMatches.get(pendingDuel.getPlayerUuid());
        if (pendingMatch == null || !pendingMatch.addConnectedBot(bot.getUniqueId(), pendingDuel)) {
            return null;
        }

        pendingBotOwners.put(bot.getUniqueId(), pendingMatch.getOwnerUuid());
        return pendingMatch;
    }

    public void requestMissingBotsLater(PendingBotMatch pendingMatch) {
        if (pendingMatch == null || pendingMatch.isComplete()) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> requestMissingBots(pendingMatch), 1L);
    }

    public Match startPendingBotMatch(PendingBotMatch pendingMatch) {
        if (pendingMatch == null || !pendingMatch.isComplete()
                || pendingBotMatches.get(pendingMatch.getOwnerUuid()) != pendingMatch) {
            return null;
        }

        boolean missingConnectedBot = false;
        for (UUID botUuid : pendingMatch.getConnectedBots()) {
            Player bot = Bukkit.getPlayer(botUuid);
            if (bot == null || !bot.isOnline()) {
                pendingBotOwners.remove(botUuid);
                pendingMatch.removeConnectedBot(botUuid);
                missingConnectedBot = true;
            }
        }
        if (missingConnectedBot) {
            requestMissingBots(pendingMatch);
            return null;
        }

        Player owner = Bukkit.getPlayer(pendingMatch.getOwnerUuid());
        KitType kitType = KitType.byId(pendingMatch.getKitTypeId());
        if (owner == null || !owner.isOnline() || kitType == null) {
            abortPendingBotMatch(pendingMatch.getOwnerUuid(), ChatColor.RED + "Bot match could not be started.");
            return null;
        }

        try {
            MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
            if (!ownerReady(owner, pendingMatch.getContext()) || kitType.isHidden()
                    || ((pendingMatch.getContext().getKind() == eu.bcz.micetpvp.match.MatchKind.BOT_DUEL
                        || pendingMatch.getContext().getKind() == eu.bcz.micetpvp.match.MatchKind.PARTY_BOT_FIGHT)
                        && !kitType.isBotDuelEnabled())) {
                abortPendingBotMatch(pendingMatch.getOwnerUuid(), ChatColor.RED + "Bot request is no longer valid."); return null;
            }
            if (pendingMatch.getContext().isPartyReplayable()
                    && !eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().validate(
                            pendingMatch.getContext(), owner, pendingMatch.getOwnerUuid())) {
                abortPendingBotMatch(pendingMatch.getOwnerUuid(), ChatColor.RED + "Party bot request is no longer valid.");
                return null;
            }
            Match match = matchHandler.startMatch(pendingMatch.buildTeams(), kitType, false, false, pendingMatch.getContext());
            if (match == null) {
                abortPendingBotMatch(pendingMatch.getOwnerUuid(),
                        ChatColor.RED + "Failed to start bot match. No suitable arena is available.");
                return null;
            }

            pendingBotMatches.remove(pendingMatch.getOwnerUuid(), pendingMatch);
            removePendingDuelsForOwner(pendingMatch.getOwnerUuid());

            for (UUID botUuid : pendingMatch.getConnectedBots()) {
                pendingBotOwners.remove(botUuid);
                activeBotMatches.put(botUuid, match);
                PendingBotDuel botRequest = pendingMatch.getBotRequest(botUuid);
                if (botRequest != null) {
                    activeBotDuels.put(botUuid, botRequest);
                }
                activeBotRequeueAllowed.put(botUuid, pendingMatch.isRequeueAllowed());

                UUID target = findAliveOpponent(match, botUuid);
                if (target != null) {
                    botTargets.put(botUuid, target);
                }
            }
            return match;
        } catch (IllegalArgumentException e) {
            abortPendingBotMatch(pendingMatch.getOwnerUuid(),
                    ChatColor.RED + "Failed to start bot match: " + e.getMessage());
            return null;
        }
    }

    private boolean ownerReady(Player owner, eu.bcz.micetpvp.match.MatchContext context) {
        if (context.getKind() == eu.bcz.micetpvp.match.MatchKind.PARTY_BOT_FIGHT) {
            eu.bcz.micetpvp.party.Party party = MicetPvP.getInstance().getPartyHandler().getParty(owner);
            return context.matchesParty(party) && party.isLeader(owner.getUniqueId());
        }
        if (context.getKind() == eu.bcz.micetpvp.match.MatchKind.BOT_DUEL) {
            if (MicetPvP.getInstance().getPartyHandler().hasParty(owner)
                    || MicetPvP.getInstance().getQueueHandler().isQueued(owner.getUniqueId())) return false;
            Match existing = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(owner);
            return existing == null ? MicetPvP.getInstance().getLobbyHandler().isInLobby(owner)
                    : existing.getState() == eu.bcz.micetpvp.match.MatchState.ENDING
                        || existing.getState() == eu.bcz.micetpvp.match.MatchState.TERMINATED;
        }
        return true;
    }

    public boolean failPendingDuel(UUID playerUuid, String requestToken, String message) {
        PendingBotDuel pendingDuel = requestToken == null || requestToken.isEmpty()
                ? findPendingDuel(playerUuid)
                : pendingBotDuels.get(requestToken);
        if (pendingDuel == null) {
            return false;
        }

        if (!playerUuid.equals(pendingDuel.getPlayerUuid()) || (requestToken != null && !requestToken.isEmpty()
                && !pendingDuel.getRequestToken().equalsIgnoreCase(requestToken))) {
            return false;
        }

        if (!pendingBotDuels.remove(pendingDuel.getRequestToken(), pendingDuel)) {
            return false;
        }

        PendingBotMatch pendingMatch = pendingBotMatches.get(playerUuid);
        if (pendingMatch != null) {
            pendingMatch.removeOutstandingRequest(pendingDuel);
            abortPendingBotMatch(playerUuid, message);
        } else {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null && player.isOnline() && message != null && !message.isEmpty()) {
                player.sendMessage(message);
            }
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

    /**
     * Returns whether a username follows a MineralBot naming rule known by
     * MicetPvP. This is intentionally public so integrations such as AquaCore
     * do not need to duplicate the bot username format.
     */
    public boolean isBotUsername(String username) {
        return this.isBotUsername(username, Collections.<String>emptyList());
    }

    /**
     * Also accepts old kit IDs which are no longer loaded or bot-enabled. The
     * extra IDs are used only for conservative migration of historical bot
     * player documents.
     */
    public boolean isBotUsername(String username, Iterable<String> additionalLegacyKitTypeIds) {
        if (this.matchesCurrentBotUsername(username)) {
            return true;
        }

        for (KitType kitType : KitType.getAllTypes()) {
            if (kitType != null
                    && kitType.isBotDuelEnabled()
                    && this.matchesLegacyBotUsername(username, kitType.getId())) {
                return true;
            }
        }

        if (additionalLegacyKitTypeIds != null) {
            for (String kitTypeId : additionalLegacyKitTypeIds) {
                if (this.matchesLegacyBotUsername(username, kitTypeId)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Exact live-request matcher. Unlike the migration matcher above, this
     * cannot classify an unrelated player merely because their name has a bot
     * shaped prefix.
     */
    public boolean isBotUsername(String username, String requestToken) {
        return this.isValidRequestToken(requestToken, REQUEST_TOKEN_LENGTH)
                && username != null
                && username.equalsIgnoreCase(BOT_USERNAME_PREFIX + requestToken);
    }

    private boolean matchesCurrentBotUsername(String username) {
        if (username == null
                || username.length() != BOT_USERNAME_PREFIX.length() + REQUEST_TOKEN_LENGTH
                || !username.startsWith(BOT_USERNAME_PREFIX)) {
            return false;
        }

        return this.isValidRequestToken(
                username.substring(BOT_USERNAME_PREFIX.length()),
                REQUEST_TOKEN_LENGTH
        );
    }

    private boolean matchesLegacyBotUsername(String username, String kitTypeId) {
        String prefix = this.toLegacyBotUsernamePrefix(kitTypeId);
        if (username == null
                || prefix == null
                || username.length() != prefix.length() + LEGACY_REQUEST_TOKEN_LENGTH
                || !username.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return false;
        }

        return this.isValidRequestToken(
                username.substring(prefix.length()),
                LEGACY_REQUEST_TOKEN_LENGTH
        );
    }

    private String toLegacyBotUsernamePrefix(String kitTypeId) {
        if (kitTypeId == null) {
            return null;
        }

        String sanitized = kitTypeId.replaceAll("[^A-Za-z0-9]", "");
        if (sanitized.isEmpty()) {
            sanitized = "Bot";
        }

        int maximumPrefixLength = MAX_MINECRAFT_USERNAME_LENGTH - LEGACY_REQUEST_TOKEN_LENGTH;
        return sanitized.length() > maximumPrefixLength
                ? sanitized.substring(0, maximumPrefixLength)
                : sanitized;
    }

    private boolean isValidRequestToken(String token, int expectedLength) {
        if (token == null || token.length() != expectedLength) {
            return false;
        }

        for (int index = 0; index < token.length(); index++) {
            if (REQUEST_TOKEN_CHARS.indexOf(token.charAt(index)) < 0) {
                return false;
            }
        }
        return true;
    }

    public boolean isPendingBot(UUID uuid) {
        return pendingBotOwners.containsKey(uuid);
    }

    public boolean cancelPendingForParticipant(UUID uuid, String message) {
        UUID ownerUuid = pendingBotOwners.get(uuid);
        if (ownerUuid != null) {
            abortPendingBotMatch(ownerUuid, message);
            return true;
        }

        for (PendingBotMatch pendingMatch : pendingBotMatches.values()) {
            if (pendingMatch.containsParticipant(uuid)) {
                abortPendingBotMatch(pendingMatch.getOwnerUuid(), message);
                return true;
            }
        }

        removePendingDuelsForOwner(uuid);
        return false;
    }

    public boolean handlePendingBotDisconnect(UUID botUuid) {
        UUID ownerUuid = pendingBotOwners.remove(botUuid);
        if (ownerUuid == null) {
            return false;
        }

        PendingBotMatch pendingMatch = pendingBotMatches.get(ownerUuid);
        if (pendingMatch == null) {
            return true;
        }

        PendingBotDuel disconnectedRequest = pendingMatch.removeConnectedBot(botUuid);
        if (disconnectedRequest != null) {
            sendBotRequestCancelled(disconnectedRequest.getRequestToken());
        }

        Player owner = Bukkit.getPlayer(ownerUuid);
        if (owner != null && owner.isOnline()) {
            owner.sendMessage(ChatColor.GRAY + "A bot disconnected during setup; requesting a replacement...");
        }
        requestMissingBots(pendingMatch);
        return true;
    }

    public void abortPendingBotMatch(UUID ownerUuid, String message) {
        PendingBotMatch pendingMatch = pendingBotMatches.remove(ownerUuid);
        removePendingDuelsForOwner(ownerUuid);
        if (pendingMatch == null) {
            return;
        }

        for (PendingBotDuel request : pendingMatch.getAllRequests()) {
            sendBotRequestCancelled(request.getRequestToken());
        }

        Player owner = Bukkit.getPlayer(ownerUuid);
        if (owner != null && owner.isOnline() && message != null && !message.isEmpty()) {
            owner.sendMessage(message);
        }

        for (UUID botUuid : pendingMatch.getConnectedBots()) {
            pendingBotOwners.remove(botUuid);
            Player bot = Bukkit.getPlayer(botUuid);
            if (bot != null && bot.isOnline()) {
                bot.kickPlayer(ChatColor.RED + "Bot match setup was cancelled.");
            }
        }
    }

    public void notifyBotRequestAccepted(Player bot, PendingBotDuel pendingDuel) {
        if (bot == null || pendingDuel == null) {
            return;
        }

        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotRequestAccepted");
            out.writeUTF(bot.getUniqueId().toString());
            out.writeUTF(pendingDuel.getRequestToken());
            sendControlPluginMessage(out.toByteArray());
        } catch (Exception e) {
            MicetPvP.getInstance().getLogger().warning("Failed to acknowledge bot request "
                    + pendingDuel.getRequestToken() + ": " + e);
        }
    }

    private void sendBotRequestCancelled(String requestToken) {
        if (requestToken == null || requestToken.isEmpty()) {
            return;
        }

        try {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotRequestCancelled");
            out.writeUTF(requestToken);
            sendControlPluginMessage(out.toByteArray());
        } catch (Exception e) {
            MicetPvP.getInstance().getLogger().warning("Failed to cancel bot request " + requestToken + ": " + e);
        }
    }

    private void sendControlPluginMessage(byte[] payload) {
        for (Player carrier : Bukkit.getOnlinePlayers()) {
            carrier.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", payload);
            return;
        }
    }

    private void removePendingDuelsForOwner(UUID ownerUuid) {
        if (ownerUuid == null) {
            return;
        }
        for (Map.Entry<String, PendingBotDuel> entry : pendingBotDuels.entrySet()) {
            PendingBotDuel pendingDuel = entry.getValue();
            if (pendingDuel != null && ownerUuid.equals(pendingDuel.getPlayerUuid())) {
                pendingBotDuels.remove(entry.getKey(), pendingDuel);
            }
        }
    }

    public boolean isBotInMatch(UUID uuid) {
        return activeBotMatches.containsKey(uuid);
    }

    public void grantAntiCheatBypass(Player bot) {
        if (bot == null) {
            return;
        }

        // Verus-fork skips injection of players marked fake, whereas its bypass permission
        // only suppresses automatic bans and does not stop checks or setbacks.
        bot.setMetadata(VERUS_FAKE_METADATA, new FixedMetadataValue(MicetPvP.getInstance(), true));
        botBypassAttachments.computeIfAbsent(bot.getUniqueId(), ignored -> {
            PermissionAttachment attachment = bot.addAttachment(MicetPvP.getInstance());
            attachment.setPermission(FF_BYPASS_PERMISSION, true);
            attachment.setPermission(VERUS_BYPASS_PERMISSION, true);
            attachment.setPermission(HAWK_BYPASS_RESYNC_PERMISSION, true);
            grantHawkCheckBypasses(attachment);
            return attachment;
        });
    }

    /** Hawk checks query individual nodes; Hawk does not register hawk.bypass.* as a parent. */
    private void grantHawkCheckBypasses(PermissionAttachment attachment) {
        Plugin hawk = Bukkit.getPluginManager().getPlugin("Hawk");
        if (hawk == null || !hawk.isEnabled()) {
            return;
        }

        try {
            Object checkManager = hawk.getClass().getMethod("getCheckManager").invoke(hawk);
            if (checkManager == null) {
                return;
            }
            Method getChecks = checkManager.getClass().getMethod("getChecks");
            for (Object check : (Iterable<?>) getChecks.invoke(checkManager)) {
                String permission = (String) check.getClass().getMethod("getBypassPermission").invoke(check);
                attachment.setPermission(permission, true);
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            MicetPvP.getInstance().getLogger().warning("Could not grant Hawk bot bypass permissions: " + e);
        }
    }

    public void revokeAntiCheatBypass(Player player) {
        if (player == null) {
            return;
        }

        player.removeMetadata(VERUS_FAKE_METADATA, MicetPvP.getInstance());
        PermissionAttachment attachment = botBypassAttachments.remove(player.getUniqueId());
        if (attachment != null) {
            player.removeAttachment(attachment);
        }
    }

    public void revokeAllAntiCheatBypasses() {
        for (Map.Entry<UUID, PermissionAttachment> entry : botBypassAttachments.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) {
                player.removeMetadata(VERUS_FAKE_METADATA, MicetPvP.getInstance());
                player.removeAttachment(entry.getValue());
            }
        }
        botBypassAttachments.clear();
    }

    public synchronized UUID getBotTarget(UUID botUuid) {
        Match match = activeBotMatches.get(botUuid);
        if (match == null) {
            return null;
        }

        MatchTeam botTeam = match.getTeam(botUuid);
        if (botTeam == null) {
            clearBotTarget(botUuid);
            return null;
        }

        UUID currentTarget = botTargets.get(botUuid);
        if (!isAliveOpponent(match, botTeam, currentTarget)) {
            currentTarget = null;
        }

        List<UUID> opponents = getAliveOpponents(match, botTeam);
        if (opponents.isEmpty()) {
            clearBotTarget(botUuid);
            return null;
        }

        UUID bestTarget = null;
        double bestScore = Double.MAX_VALUE;
        for (UUID opponentUuid : opponents) {
            double score = scoreTarget(match, botTeam, botUuid, opponentUuid, currentTarget);
            if (score < bestScore || (score == bestScore
                    && (bestTarget == null || opponentUuid.compareTo(bestTarget) < 0))) {
                bestTarget = opponentUuid;
                bestScore = score;
            }
        }

        if (bestTarget == null) {
            clearBotTarget(botUuid);
            return null;
        }

        if (currentTarget == null) {
            setBotTarget(botUuid, bestTarget);
            return bestTarget;
        }

        if (currentTarget.equals(bestTarget)) {
            return currentTarget;
        }

        long now = System.currentTimeMillis();
        long lastSwitch = botTargetSwitchTimes.getOrDefault(botUuid, 0L);
        if (now - lastSwitch < TARGET_SWITCH_COOLDOWN_MILLIS) {
            return currentTarget;
        }

        double currentScore = scoreTarget(match, botTeam, botUuid, currentTarget, currentTarget);
        if (bestScore + TARGET_SWITCH_MARGIN < currentScore) {
            setBotTarget(botUuid, bestTarget);
            return bestTarget;
        }

        return currentTarget;
    }

    private UUID findAliveOpponent(Match match, UUID botUuid) {
        MatchTeam botTeam = match.getTeam(botUuid);
        if (botTeam == null) {
            return null;
        }

        for (MatchTeam team : match.getTeams()) {
            if (team == botTeam) {
                continue;
            }
            for (UUID member : team.getAliveMembers()) {
                return member;
            }
        }
        return null;
    }

    private List<UUID> getAliveOpponents(Match match, MatchTeam botTeam) {
        List<UUID> opponents = new ArrayList<>();
        for (MatchTeam team : match.getTeams()) {
            if (team != botTeam) {
                for (UUID opponentUuid : team.getAliveMembers()) {
                    Player opponent = Bukkit.getPlayer(opponentUuid);
                    if (opponent != null && opponent.isOnline()) {
                        opponents.add(opponentUuid);
                    }
                }
            }
        }
        return opponents;
    }

    private boolean isAliveOpponent(Match match, MatchTeam botTeam, UUID candidateUuid) {
        if (candidateUuid == null) {
            return false;
        }
        MatchTeam candidateTeam = match.getTeam(candidateUuid);
        return candidateTeam != null && candidateTeam != botTeam;
    }

    private double scoreTarget(Match match, MatchTeam botTeam, UUID botUuid, UUID targetUuid,
            UUID currentTarget) {
        double distanceScore = distanceSquared(botUuid, targetUuid);
        if (distanceScore == Double.MAX_VALUE) {
            return distanceScore;
        }

        double engagementPenalty = 0.0D;
        for (Map.Entry<UUID, UUID> assignment : botTargets.entrySet()) {
            UUID otherBotUuid = assignment.getKey();
            if (otherBotUuid.equals(botUuid) || !targetUuid.equals(assignment.getValue())
                    || activeBotMatches.get(otherBotUuid) != match
                    || match.getTeam(otherBotUuid) != botTeam) {
                continue;
            }

            double teammateDistance = distanceSquared(otherBotUuid, targetUuid);
            engagementPenalty += teammateDistance <= NEARBY_ENGAGEMENT_DISTANCE_SQUARED
                    ? TARGET_ENGAGEMENT_PENALTY
                    : TARGET_DISTANT_ENGAGEMENT_PENALTY;
        }

        double stickiness = targetUuid.equals(currentTarget) ? TARGET_STICKINESS_BONUS : 0.0D;
        return distanceScore + engagementPenalty - stickiness;
    }

    private double distanceSquared(UUID firstUuid, UUID secondUuid) {
        Player first = Bukkit.getPlayer(firstUuid);
        Player second = Bukkit.getPlayer(secondUuid);
        if (first == null || second == null || !first.isOnline() || !second.isOnline()) {
            return Double.MAX_VALUE;
        }

        Location firstLocation = first.getLocation();
        Location secondLocation = second.getLocation();
        if (firstLocation.getWorld() == null || secondLocation.getWorld() == null
                || !firstLocation.getWorld().equals(secondLocation.getWorld())) {
            return Double.MAX_VALUE;
        }

        double deltaX = firstLocation.getX() - secondLocation.getX();
        double deltaY = (firstLocation.getY() - secondLocation.getY()) * 0.65D;
        double deltaZ = firstLocation.getZ() - secondLocation.getZ();
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ;
    }

    private void setBotTarget(UUID botUuid, UUID targetUuid) {
        UUID previousTarget = botTargets.put(botUuid, targetUuid);
        if (!targetUuid.equals(previousTarget)) {
            botTargetSwitchTimes.put(botUuid, System.currentTimeMillis());
        }
    }

    private void clearBotTarget(UUID botUuid) {
        botTargets.remove(botUuid);
        botTargetSwitchTimes.remove(botUuid);
    }

    public Set<UUID> getBotFriendlyUuids(UUID botUuid) {
        Match match = activeBotMatches.get(botUuid);
        if (match == null) {
            return Collections.emptySet();
        }

        MatchTeam team = match.getPreviousTeam(botUuid);
        if (team == null) {
            return Collections.emptySet();
        }

        Set<UUID> friendlies = new HashSet<>(team.getAllMembers());
        friendlies.remove(botUuid);
        return friendlies;
    }

    public Set<UUID> getBotOpponentUuids(UUID botUuid) {
        Match match = activeBotMatches.get(botUuid);
        MatchTeam botTeam = match == null ? null : match.getPreviousTeam(botUuid);
        if (match == null || botTeam == null) {
            return Collections.emptySet();
        }

        Set<UUID> opponents = new HashSet<>();
        for (MatchTeam team : match.getTeams()) {
            if (team != botTeam) {
                opponents.addAll(team.getAllMembers());
            }
        }
        return opponents;
    }

    public Match getBotMatch(UUID botUuid) {
        return activeBotMatches.get(botUuid);
    }

    public PendingBotDuel getActiveDuel(UUID botUuid) {
        return activeBotDuels.get(botUuid);
    }

    public boolean isBotRequeueAllowed(UUID botUuid) {
        return activeBotRequeueAllowed.getOrDefault(botUuid, false);
    }

    public boolean isBotMatch(Match match) {
        return match != null && activeBotMatches.containsValue(match);
    }

    public void cleanupBotMatch(UUID botUuid) {
        activeBotMatches.remove(botUuid);
        activeBotDuels.remove(botUuid);
        activeBotRequeueAllowed.remove(botUuid);
        clearBotTarget(botUuid);
    }

    public Iterable<UUID> getActiveBots() {
        return new ArrayList<>(activeBotMatches.keySet());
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

        for (Map.Entry<String, PendingBotDuel> entry : pendingBotDuels.entrySet()) {
            PendingBotDuel pendingDuel = entry.getValue();
            if (pendingDuel == null || now - pendingDuel.getCreatedAtMillis() < PENDING_TIMEOUT_MILLIS) {
                continue;
            }

            UUID playerUuid = pendingDuel.getPlayerUuid();
            if (pendingBotDuels.remove(entry.getKey(), pendingDuel)) {
                String timeoutMessage = ChatColor.RED + "Bot match request timed out. Please try again.";
                PendingBotMatch pendingMatch = pendingBotMatches.get(playerUuid);
                if (pendingMatch != null) {
                    pendingMatch.removeOutstandingRequest(pendingDuel);
                    abortPendingBotMatch(playerUuid, timeoutMessage);
                } else {
                    Player player = Bukkit.getPlayer(playerUuid);
                    if (player != null && player.isOnline()) {
                        player.sendMessage(timeoutMessage);
                    }
                }

                MicetPvP.getInstance().getLogger().warning("Expired pending bot request removed for player "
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
        for (PendingBotMatch pendingMatch : pendingBotMatches.values()) {
            if (pendingMatch.containsRequestToken(token)) {
                return true;
            }
        }
        for (PendingBotDuel activeDuel : activeBotDuels.values()) {
            if (activeDuel != null && activeDuel.getRequestToken().equalsIgnoreCase(token)) {
                return true;
            }
        }
        return false;
    }
}
