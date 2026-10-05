package eu.bcz.micetpvp.Micet.listener;

import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.PostMatchItems;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.util.InventoryUtils;
import eu.bcz.micetpvp.util.ItemListener;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import eu.bcz.micetpvp.kittype.KitType;
import lombok.Getter;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MatchRequeueListener extends ItemListener {

    private static final int REQUEUE_TIMEOUT_SECONDS = 30;
    private static final Map<UUID, RequeueData> requeueDataMap = new ConcurrentHashMap<>();
    private static boolean cleanupTaskStarted = false;

    public MatchRequeueListener() {
        addHandler(QueueItems.REQUEUE_ITEM, this::handleRequeue);
        
        // Start the cleanup task only once
        startCleanupTask();
    }
    
    private static synchronized void startCleanupTask() {
        if (cleanupTaskStarted) {
            return;
        }
        cleanupTaskStarted = true;
        
        // Remove expired requeue entries
        Bukkit.getScheduler().runTaskTimer(MicetPvP.getInstance(), () -> {
            Iterator<Map.Entry<UUID, RequeueData>> iterator = requeueDataMap.entrySet().iterator();

            while (iterator.hasNext()) {
                Map.Entry<UUID, RequeueData> entry = iterator.next();
                RequeueData requeueData = entry.getValue();

                if (requeueData.isExpired()) {
                    Player player = Bukkit.getPlayer(entry.getKey());

                    if (player != null && player.isOnline()) {
                        // Reset inventory to remove the expired requeue item
                        InventoryUtils.resetInventoryDelayed(player);
                    }

                    iterator.remove();
                }
            }
        }, 20L, 20L);
    }

    public static boolean hasRequeueData(UUID uuid) {
        RequeueData data = requeueDataMap.get(uuid);
        return data != null && !data.isExpired();
    }

    public static void pushData(UUID uuid, KitType kitType, boolean ranked) {
        pushData(uuid, kitType, ranked, null);
    }
    public static void pushData(UUID uuid, KitType kitType, boolean ranked,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        pushData(uuid, kitType, ranked, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    public static void pushData(UUID uuid, KitType kitType, boolean ranked,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        requeueDataMap.put(uuid, new RequeueData(kitType, ranked, REQUEUE_TIMEOUT_SECONDS, kbSelection, mode));
    }

    public static void pushBotDuelData(UUID uuid, KitType kitType, BotDifficulty difficulty, int botLatencyMillis) {
        pushBotDuelData(uuid, kitType, difficulty, botLatencyMillis, null);
    }
    public static void pushBotDuelData(UUID uuid, KitType kitType, BotDifficulty difficulty, int botLatencyMillis, java.util.Set<String> range) {
        pushBotDuelData(uuid, kitType, difficulty, botLatencyMillis, range, null);
    }
    public static void pushBotDuelData(UUID uuid, KitType kitType, BotDifficulty difficulty, int botLatencyMillis,
            java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        pushBotDuelData(uuid, kitType, difficulty, botLatencyMillis, range, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    public static void pushBotDuelData(UUID uuid, KitType kitType, BotDifficulty difficulty, int botLatencyMillis,
            java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        RequeueData data = new RequeueData(kitType, false, difficulty, botLatencyMillis,
                REQUEUE_TIMEOUT_SECONDS, kbSelection, mode);
        data.mapRange = eu.bcz.micetpvp.preference.PlayerPreferences.snapshot(range);
        requeueDataMap.put(uuid, data);
    }
    
    public static void removeData(UUID uuid) {
        requeueDataMap.remove(uuid);
    }

    @Getter
    public static class RequeueData {
        private java.util.Set<String> mapRange;
        private final KitType kitType;
        private final boolean ranked;
        private final BotDifficulty botDifficulty;
        private final int botLatencyMillis;
        private final Instant expiresAt;
        private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
        private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;
        
        public RequeueData(KitType kitType, boolean ranked, int durationSeconds) {
            this(kitType, ranked, durationSeconds, null);
        }
        public RequeueData(KitType kitType, boolean ranked, int durationSeconds,
                eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
            this(kitType, ranked, null, 0, durationSeconds, kbSelection);
        }

        public RequeueData(KitType kitType, boolean ranked, int durationSeconds,
                eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
            this(kitType, ranked, null, 0, durationSeconds, kbSelection, mode);
        }

        public RequeueData(KitType kitType, BotDifficulty botDifficulty, int botLatencyMillis, int durationSeconds) {
            this(kitType, false, botDifficulty, botLatencyMillis, durationSeconds, null);
        }

        private RequeueData(KitType kitType, boolean ranked, BotDifficulty botDifficulty, int botLatencyMillis,
                int durationSeconds, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
            this(kitType, ranked, botDifficulty, botLatencyMillis, durationSeconds, kbSelection,
                    eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
        }
        private RequeueData(KitType kitType, boolean ranked, BotDifficulty botDifficulty, int botLatencyMillis,
                int durationSeconds, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
            this.kitType = kitType;
            this.ranked = ranked;
            this.botDifficulty = botDifficulty;
            this.botLatencyMillis = botLatencyMillis;
            this.expiresAt = Instant.now().plusSeconds(durationSeconds);
            this.kbSelection = kbSelection;
            this.buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
        }

        public boolean isBotDuel() {
            return botDifficulty != null;
        }
        
        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    private void handleRequeue(Player player) {
        if (BotDuelHandler.getInstance().isBotInMatch(player.getUniqueId())) return;
        Match current = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        if (MicetPvP.getInstance().getPartyHandler().hasParty(player)
                || (current != null && current.getContext().isPartyReplayable())) {
            eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().replay(player);
            return;
        }
        int requeueSlot = player.getInventory().getHeldItemSlot();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(player);

        if (match == null) {
            // Check if player just finished a match (handled by LobbyHandler, but good for
            // safety)
            attemptRequeueFromStoredData(player, null);
            return;
        }

        if (match.getState() != MatchState.ENDING && match.getState() != MatchState.TERMINATED) {
            player.sendMessage(ChatColor.RED + "You can only queue for a new match when this one ends.");
            return;
        }

        if (attemptBotDuelRequeueFromStoredData(player)) {
            return;
        }
        if (match.getContext().isBotMatch()) {
            player.sendMessage(ChatColor.RED + "Bot replay has expired. Please request a new bot duel.");
            return;
        }

        // Logic for requeueing
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        if (team == null) { // Pure spectator (not a player who died)
            if (attemptRequeueFromStoredData(player, requeueSlot))
                return;
            return;
        }

        // Use the previous match data to requeue
        // Since we are in the match, we can just use the kit type and queue
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();
        boolean ranked = match.isRanked();

        // Check if player is already in a queue
        if (queueHandler.isQueued(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You are already in a queue.");
            return;
        }

        joinPublicQueue(player, match.getKitType(), ranked,
                requeueSlot, match.getContext().getKbSelection(), match.getContext().getBuildUhcMode());
    }

    private boolean attemptRequeueFromStoredData(Player player, Integer postMatchRequeueSlot) {
        if (hasRequeueData(player.getUniqueId())) {
            RequeueData data = requeueDataMap.get(player.getUniqueId());
            QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();

            if (data.isBotDuel()) {
                requestBotDuelRequeue(player);
                return true;
            }

            if (queueHandler.isQueued(player.getUniqueId())) {
                player.sendMessage(ChatColor.RED + "You are already in a queue.");
                return true;
            }

            return joinPublicQueue(player, data.getKitType(), data.isRanked(),
                    postMatchRequeueSlot, data.getKbSelection(), data.getBuildUhcMode());
        }
        return false;
    }

    private boolean joinPublicQueue(Player player, KitType kit, boolean ranked, Integer requeueSlot,
            KbSelection selection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (!player.isOnline()) return false;
        if (NoMisplaceKb.isKit(kit) && (selection == null || selection.isCustom())) {
            NoMisplaceKb.chooseQueue(player, kit, ranked, false,
                    preset -> joinPublicQueue(player, kit, ranked, requeueSlot, preset, mode));
            return true; // Handled by the menu; closing it does not join a queue.
        }
        QueueHandler queues = MicetPvP.getInstance().getQueueHandler();
        boolean joined = requeueSlot == null
                ? queues.joinQueue(player, kit, ranked, selection, mode)
                : queues.joinQueueFromPostMatchRequeueItem(player, kit, ranked, requeueSlot, selection, mode);
        if (joined) player.updateInventory();
        return joined;
    }

    private boolean attemptBotDuelRequeueFromStoredData(Player player) {
        RequeueData data = requeueDataMap.get(player.getUniqueId());
        if (data == null || data.isExpired() || !data.isBotDuel()) {
            return false;
        }

        requestBotDuelRequeue(player);
        return true;
    }

    private void requestBotDuelRequeue(Player player) {
        RequeueData data = requeueDataMap.get(player.getUniqueId());
        if (data == null || data.isExpired() || !data.isBotDuel()) {
            return;
        }

        QueueItems.clearPostMatchRequeueItems(player);
        PostMatchItems.clearReturnToLobbyItem(player);
        player.updateInventory();
        BotDuelHandler.getInstance().requestBotDuel(
                player,
                data.getKitType(),
                data.getBotDifficulty(),
                data.getBotLatencyMillis(), data.getMapRange(), data.getKbSelection(), data.getBuildUhcMode()
        );
    }
}
