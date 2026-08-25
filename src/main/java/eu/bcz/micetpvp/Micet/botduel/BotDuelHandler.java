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
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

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

    private static final String GRIM_BYPASS_PERMISSION = "beloti.bypass";
    private static final String FF_BYPASS_PERMISSION = "fairfight.bypass";
    private static final String VERUS_BYPASS_PERMISSION = "verus.bypass";
    private static final String REQUEST_TOKEN_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int REQUEST_TOKEN_LENGTH = 4;
    private static final long PENDING_TIMEOUT_MILLIS = 12_000L;
    private static final long NEXT_BOT_DELAY_TICKS = 20L;

    private static final BotDuelHandler instance = new BotDuelHandler();

    /** Current one-bot request for each match owner. */
    private final Map<UUID, PendingBotDuel> pendingBotDuels = new ConcurrentHashMap<>();
    /** Whole match bootstrap, including bots which have already joined. */
    private final Map<UUID, PendingBotMatch> pendingBotMatches = new ConcurrentHashMap<>();
    /** Connected pre-match bot -> pending match owner. */
    private final Map<UUID, UUID> pendingBotOwners = new ConcurrentHashMap<>();

    private final Map<UUID, Match> activeBotMatches = new ConcurrentHashMap<>();
    private final Map<UUID, PendingBotDuel> activeBotDuels = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> activeBotRequeueAllowed = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> botTargets = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> botBypassAttachments = new ConcurrentHashMap<>();
    private BukkitTask pendingCleanupTask;

    private BotDuelHandler() {
    }

    public static BotDuelHandler getInstance() {
        return instance;
    }

    private PendingBotDuel registerPendingDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty,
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
        return pendingBotDuels.containsKey(playerUuid) || pendingBotMatches.containsKey(playerUuid);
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
                "Bot Duel"
        );
        return pendingMatch == null ? null : getPendingDuel(player.getUniqueId());
    }

    public PendingBotMatch requestPartyBotFight(Player owner, Collection<UUID> partyMembers, KitType kitType,
            BotDifficulty difficulty, int latencyMillis) {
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
                "Party Vs Bot"
        );
    }

    public PendingBotMatch requestSplitBotBalance(Player owner, Collection<UUID> teamOne,
            Collection<UUID> teamTwo, int botTeamIndex, KitType kitType) {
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
                "Balanced Split Match"
        );
    }

    private PendingBotMatch requestBotMatch(Player owner, List<? extends Collection<UUID>> teams,
            int botTeamIndex, int botCount, KitType kitType, BotDifficulty difficulty, int latencyMillis,
            boolean requireBotDuelEnabled, boolean requeueAllowed, String displayName) {
        if (owner == null || !owner.isOnline()) {
            return null;
        }

        if (kitType == null || difficulty == null || teams.size() < 2
                || botTeamIndex < 0 || botTeamIndex >= teams.size() || botCount < 1) {
            owner.sendMessage(ChatColor.RED + "Invalid bot match request.");
            return null;
        }

        if (requireBotDuelEnabled && !kitType.isBotDuelEnabled()) {
            owner.sendMessage(ChatColor.RED + "This kit is currently disabled for bot matches.");
            return null;
        }

        if (latencyMillis < 0) {
            owner.sendMessage(ChatColor.RED + "Bot latency cannot be negative.");
            return null;
        }

        if (hasPendingDuel(owner.getUniqueId())) {
            owner.sendMessage(ChatColor.RED + "You already have a pending bot match request. Please wait...");
            return null;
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

        if (pendingBotMatches.putIfAbsent(owner.getUniqueId(), pendingMatch) != null) {
            owner.sendMessage(ChatColor.RED + "You already have a pending bot match request. Please wait...");
            return null;
        }

        owner.sendMessage(ChatColor.AQUA + "Requesting " + ChatColor.WHITE + displayName + ChatColor.AQUA
                + " (" + ChatColor.WHITE + ChatColor.stripColor(kitType.getDisplayName())
                + ChatColor.GRAY + ", " + difficulty.getFormattedName()
                + ChatColor.GRAY + ", " + ChatColor.WHITE + latencyMillis + "ms" + ChatColor.AQUA + ")...");

        if (!requestNextBot(pendingMatch)) {
            return null;
        }
        return pendingMatch;
    }

    private boolean requestNextBot(PendingBotMatch pendingMatch) {
        if (pendingMatch == null || pendingMatch.isComplete()
                || pendingBotMatches.get(pendingMatch.getOwnerUuid()) != pendingMatch) {
            return false;
        }

        Player owner = Bukkit.getPlayer(pendingMatch.getOwnerUuid());
        if (owner == null || !owner.isOnline()) {
            abortPendingBotMatch(pendingMatch.getOwnerUuid(), null);
            return false;
        }

        PendingBotDuel pendingDuel = registerPendingDuel(
                pendingMatch.getOwnerUuid(),
                pendingMatch.getKitTypeId(),
                pendingMatch.getDifficulty(),
                pendingMatch.getLatencyMillis()
        );
        pendingMatch.setCurrentRequestToken(pendingDuel.getRequestToken());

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
            owner.sendMessage(ChatColor.GRAY + "Requesting bot " + ChatColor.WHITE
                    + (pendingMatch.getConnectedBotCount() + 1) + ChatColor.GRAY + "/" + ChatColor.WHITE
                    + pendingMatch.getExpectedBotCount() + ChatColor.GRAY + "...");
            return true;
        } catch (Exception e) {
            pendingBotDuels.remove(owner.getUniqueId(), pendingDuel);
            abortPendingBotMatch(owner.getUniqueId(), ChatColor.RED + "Failed to send bot match request.");
            e.printStackTrace();
            return false;
        }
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

    public void requestNextBotLater(PendingBotMatch pendingMatch) {
        if (pendingMatch == null || pendingMatch.isComplete()) {
            return;
        }

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> requestNextBot(pendingMatch),
                NEXT_BOT_DELAY_TICKS);
    }

    public Match startPendingBotMatch(PendingBotMatch pendingMatch) {
        if (pendingMatch == null || !pendingMatch.isComplete()
                || pendingBotMatches.get(pendingMatch.getOwnerUuid()) != pendingMatch) {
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
            Match match = matchHandler.startMatch(pendingMatch.buildTeams(), kitType, false, false);
            if (match == null) {
                abortPendingBotMatch(pendingMatch.getOwnerUuid(),
                        ChatColor.RED + "Failed to start bot match. No suitable arena is available.");
                return null;
            }

            pendingBotMatches.remove(pendingMatch.getOwnerUuid(), pendingMatch);
            pendingBotDuels.remove(pendingMatch.getOwnerUuid());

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

        if (pendingBotMatches.containsKey(playerUuid)) {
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

        pendingBotDuels.remove(uuid);
        return false;
    }

    public void abortPendingBotMatch(UUID ownerUuid, String message) {
        PendingBotMatch pendingMatch = pendingBotMatches.remove(ownerUuid);
        pendingBotDuels.remove(ownerUuid);
        if (pendingMatch == null) {
            return;
        }

        Player owner = Bukkit.getPlayer(ownerUuid);
        if (owner != null && owner.isOnline() && message != null && !message.isEmpty()) {
            owner.sendMessage(message);
        }

        for (UUID botUuid : pendingMatch.getConnectedBots()) {
            pendingBotOwners.remove(botUuid);
            Player bot = Bukkit.getPlayer(botUuid);
            if (bot != null && bot.isOnline()) {
                revokeAntiCheatBypass(bot);
                bot.kickPlayer(ChatColor.RED + "Bot match setup was cancelled.");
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

    public UUID getBotTarget(UUID botUuid) {
        Match match = activeBotMatches.get(botUuid);
        if (match == null) {
            return null;
        }

        MatchTeam botTeam = match.getTeam(botUuid);
        if (botTeam == null) {
            return null;
        }

        UUID currentTarget = botTargets.get(botUuid);
        if (currentTarget != null) {
            MatchTeam targetTeam = match.getTeam(currentTarget);
            if (targetTeam != null && targetTeam != botTeam) {
                return currentTarget;
            }
        }

        UUID nextTarget = findAliveOpponent(match, botUuid);
        if (nextTarget == null) {
            botTargets.remove(botUuid);
        } else {
            botTargets.put(botUuid, nextTarget);
        }
        return nextTarget;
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
        botTargets.remove(botUuid);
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

        for (Map.Entry<UUID, PendingBotDuel> entry : pendingBotDuels.entrySet()) {
            PendingBotDuel pendingDuel = entry.getValue();
            if (pendingDuel == null || now - pendingDuel.getCreatedAtMillis() < PENDING_TIMEOUT_MILLIS) {
                continue;
            }

            UUID playerUuid = entry.getKey();
            if (pendingBotDuels.remove(playerUuid, pendingDuel)) {
                String timeoutMessage = ChatColor.RED + "Bot match request timed out. Please try again.";
                if (pendingBotMatches.containsKey(playerUuid)) {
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
