package eu.bcz.micetpvp.queue;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.PostMatchItems;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.queue.listener.QueueGeneralListener;
import eu.bcz.micetpvp.queue.listener.QueueInviteListener;
import eu.bcz.micetpvp.queue.listener.QueueItemListener;
import eu.bcz.micetpvp.util.InventoryUtils;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;

public final class QueueHandler {

    public static final int RANKED_WINDOW_GROWTH_PER_SECOND = 5;
    private static final long REQUEUE_LEAVE_QUEUE_DELAY_TICKS = 10L;

    private static final String JOIN_SOLO_MESSAGE = ChatColor.WHITE + "You were added to " + ChatColor.AQUA + "%s %s" + ChatColor.WHITE + " queue.";
    private static final String LEAVE_SOLO_MESSAGE = ChatColor.RED + "You were removed from the queue.";
    private static final String JOIN_PARTY_MESSAGE = ChatColor.WHITE + "Your party was added to " + ChatColor.AQUA + "%s %s" + ChatColor.WHITE + " queue.";
    private static final String LEAVE_PARTY_MESSAGE = ChatColor.RED + "Your party was removed from queue.";

    // we never call .put outside of the constructor so no concurrency is needed
    // (KitType type, boolean ranked) -> MatchQueue
    private final Table<KitType, Boolean, MatchQueue> soloQueues = HashBasedTable.create();
    private final Table<KitType, Boolean, MatchQueue> partyQueues = HashBasedTable.create();

    // maps players (and parties) to their entry for fast O(1) lookup
    private final Map<UUID, SoloMatchQueueEntry> soloQueueCache = new ConcurrentHashMap<>();
    private final Map<Party, PartyMatchQueueEntry> partyQueueCache = new ConcurrentHashMap<>();

    // because this is called very often (it's on the lobby scoreboard)
    // we cache every second (per KitType counts aren't cached, however)
    @Getter private int queuedCount = 0;

    public QueueHandler() {
        Bukkit.getPluginManager().registerEvents(new QueueGeneralListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new QueueItemListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new QueueInviteListener(this), MicetPvP.getInstance());

        for (KitType kitType : KitType.getAllTypes()) {
            soloQueues.put(kitType, true, new MatchQueue(kitType, true));
            soloQueues.put(kitType, false, new MatchQueue(kitType, false));

            partyQueues.put(kitType, true, new MatchQueue(kitType, true));
            partyQueues.put(kitType, false, new MatchQueue(kitType, false));
        }

        Bukkit.getScheduler().runTaskTimer(MicetPvP.getInstance(), () -> {
            soloQueues.values().forEach(MatchQueue::tick);
            partyQueues.values().forEach(MatchQueue::tick);

            int i = 0;

            for (MatchQueue queue : soloQueues.values()) {
                i += queue.countPlayersQueued();
            }

            for (MatchQueue queue : partyQueues.values()) {
                i += queue.countPlayersQueued();
            }

            queuedCount = i;
        }, 20L, 20L);
    }

    public void addQueues(KitType kitType) {
        soloQueues.put(kitType, true, new MatchQueue(kitType, true));
        soloQueues.put(kitType, false, new MatchQueue(kitType, false));

        partyQueues.put(kitType, true, new MatchQueue(kitType, true));
        partyQueues.put(kitType, false, new MatchQueue(kitType, false));
    }

    public void removeQueues(KitType kitType) {
        soloQueues.remove(kitType, true);
        soloQueues.remove(kitType, false);

        partyQueues.remove(kitType, true);
        partyQueues.remove(kitType, false);
    }

    public int countPlayersQueued(KitType kitType, boolean ranked) {
        return soloQueues.get(kitType, ranked).countPlayersQueued() + partyQueues.get(kitType, ranked).countPlayersQueued();
    }

    public boolean joinQueue(Player player, KitType kitType, boolean ranked) {
        return joinQueue(player, kitType, ranked, null);
    }

    public eu.bcz.micetpvp.nomisplace.KbQueuePopulation getKbPopulation(KitType kitType, boolean ranked,
            boolean party, eu.bcz.micetpvp.nomisplace.KbSelection selection) {
        MatchQueue queue = (party ? partyQueues : soloQueues).get(kitType, ranked);
        int queued = queue == null ? 0 : queue.countPlayersQueued(selection);
        int fighting = MicetPvP.getInstance().getMatchHandler()
                .countPlayersPlayingQueueMatches(kitType, ranked, party, selection);
        return new eu.bcz.micetpvp.nomisplace.KbQueuePopulation(queued, fighting);
    }

    public eu.bcz.micetpvp.builduhc.BuildUhcQueuePopulation getBuildUhcPopulation(KitType kitType,
            boolean ranked, boolean party, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        MatchQueue queue = (party ? partyQueues : soloQueues).get(kitType, ranked);
        int queued = queue == null ? 0 : queue.countPlayersQueued(mode);
        int fighting = MicetPvP.getInstance().getMatchHandler()
                .countPlayersPlayingBuildUhcQueueMatches(kitType, ranked, party, mode);
        return new eu.bcz.micetpvp.builduhc.BuildUhcQueuePopulation(queued, fighting);
    }

    public boolean joinQueue(Player player, KitType kitType, boolean ranked,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return joinQueue(player, kitType, ranked, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public boolean joinQueue(Player player, KitType kitType, boolean ranked,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        return joinQueue(player, kitType, ranked, null, kbSelection, mode);
    }

    public boolean joinQueueFromPostMatchRequeueItem(Player player, KitType kitType, boolean ranked, int requeueSlot) {
        return joinQueueFromPostMatchRequeueItem(player, kitType, ranked, requeueSlot, null);
    }

    public boolean joinQueueFromPostMatchRequeueItem(Player player, KitType kitType, boolean ranked, int requeueSlot,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return joinQueueFromPostMatchRequeueItem(player, kitType, ranked, requeueSlot, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public boolean joinQueueFromPostMatchRequeueItem(Player player, KitType kitType, boolean ranked, int requeueSlot,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        return joinQueue(player, kitType, ranked, QueueItems.normalizeHotbarSlot(requeueSlot), kbSelection, mode);
    }

    private boolean joinQueue(Player player, KitType kitType, boolean ranked, Integer requeueSlot,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (!player.isOnline()) return false;
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validateQueue(kitType, kbSelection, player)) return false;
        if (!MicetPvPValidation.canJoinQueue(player)) {
            return false;
        }

        MatchQueue queue = soloQueues.get(kitType, ranked);
        SoloMatchQueueEntry entry = new SoloMatchQueueEntry(queue, player.getUniqueId(), kbSelection, mode);

        queue.addToQueue(entry);
        soloQueueCache.put(player.getUniqueId(), entry);

        refreshQueueDisplay(player);

        player.sendMessage(String.format(JOIN_SOLO_MESSAGE, ranked ? "Ranked" : "Unranked", ChatColor.AQUA + kitType.getDisplayName()));
        if (kbSelection != null) player.sendMessage(ChatColor.GRAY + "KB: " + kbSelection.getDisplayName());
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType))
            player.sendMessage(ChatColor.GRAY + "玩法: " + mode.getDisplayName());

        if (MicetPvP.getInstance().getPostMatchItemController() != null
                && MicetPvP.getInstance().getPostMatchItemController().queueJoined(player, entry, requeueSlot != null)) {
            return true;
        }
        if (requeueSlot != null) {
            applyPostMatchRequeueQueueItems(player, ranked, requeueSlot);
        } else if (!isInPostMatchState(player)) {
            InventoryUtils.resetInventoryDelayed(player);
        } else {
            QueueItems.applyPostMatchSoloQueueItems(player, ranked);
        }
        return true;
    }

    private boolean isInPostMatchState(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        return match != null && (match.getState() == MatchState.ENDING || match.getState() == MatchState.TERMINATED);
    }

    public boolean leaveQueue(Player player, boolean silent) {
        MatchQueueEntry entry = getQueueEntry(player.getUniqueId());

        if (entry == null) {
            return false;
        }

        MatchQueue queue = entry.getQueue();

        queue.removeFromQueue(entry);
        soloQueueCache.remove(player.getUniqueId());
        refreshQueueDisplay(player);

        if (!silent) {
            player.sendMessage(String.format(LEAVE_SOLO_MESSAGE, queue.isRanked() ? "Ranked" : "Unranked", ChatColor.AQUA + queue.getKitType().getDisplayName()));
        }

        if (MicetPvP.getInstance().getPostMatchItemController() == null
                || !MicetPvP.getInstance().getPostMatchItemController().refresh(player)) {
            InventoryUtils.resetInventoryDelayed(player);
        }
        return true;
    }

    public boolean joinQueue(Party party, KitType kitType, boolean ranked) {
        return joinQueue(party, kitType, ranked, null);
    }

    public boolean joinQueue(Party party, KitType kitType, boolean ranked,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        return joinQueue(party, kitType, ranked, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public boolean joinQueue(Party party, KitType kitType, boolean ranked,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        Player leader = Bukkit.getPlayer(party.getLeader());
        if (leader == null || !leader.isOnline()) return false;
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validateQueue(kitType, kbSelection, leader)) return false;
        if (!MicetPvPValidation.canJoinQueue(party)) {
            return false;
        }

        MatchQueue queue = partyQueues.get(kitType, ranked);
        PartyMatchQueueEntry entry = new PartyMatchQueueEntry(queue, party, kbSelection, mode);

        queue.addToQueue(entry);
        partyQueueCache.put(party, entry);
        refreshQueueDisplay(party);

        party.message(String.format(JOIN_PARTY_MESSAGE, ranked ? "Ranked" : "Unranked", ChatColor.AQUA + kitType.getDisplayName()));
        if (kbSelection != null) party.message(ChatColor.GRAY + "KB: " + kbSelection.getDisplayName());
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType))
            party.message(ChatColor.GRAY + "玩法: " + mode.getDisplayName());
        party.resetInventoriesDelayed();
        return true;
    }

    public boolean leaveQueue(Party party, boolean silent) {
        MatchQueueEntry entry = getQueueEntry(party);

        if (entry == null) {
            return false;
        }

        MatchQueue queue = entry.getQueue();

        queue.removeFromQueue(entry);
        partyQueueCache.remove(party);
        refreshQueueDisplay(party);

        if (!silent) {
            party.message(String.format(LEAVE_PARTY_MESSAGE, queue.isRanked() ? "Ranked" : "Unranked", ChatColor.AQUA + queue.getKitType().getDisplayName()));
        }

        party.resetInventoriesDelayed();
        return true;
    }

    public boolean isQueued(UUID player) {
        return soloQueueCache.containsKey(player);
    }

    public boolean isQueuedRanked(UUID player) {
        SoloMatchQueueEntry entry = getQueueEntry(player);
        return entry != null && entry.getQueue().isRanked();
    }

    public boolean isQueuedUnranked(UUID player) {
        SoloMatchQueueEntry entry = getQueueEntry(player);
        return entry != null && !entry.getQueue().isRanked();
    }

    public SoloMatchQueueEntry getQueueEntry(UUID player) {
        return soloQueueCache.get(player);
    }

    public boolean isQueued(Party party) {
        return partyQueueCache.containsKey(party);
    }

    public boolean isQueuedRanked(Party party) {
        PartyMatchQueueEntry entry = getQueueEntry(party);
        return entry != null && entry.getQueue().isRanked();
    }

    public boolean isQueuedUnranked(Party party) {
        PartyMatchQueueEntry entry = getQueueEntry(party);
        return entry != null && !entry.getQueue().isRanked();
    }


    public PartyMatchQueueEntry getQueueEntry(Party party) {
        return partyQueueCache.get(party);
    }

    void removeFromQueueCache(MatchQueueEntry entry) {
        if (entry instanceof SoloMatchQueueEntry) {
            UUID playerId = ((SoloMatchQueueEntry) entry).getPlayer();
            soloQueueCache.remove(playerId);
            refreshQueueDisplay(Bukkit.getPlayer(playerId));
        } else if (entry instanceof PartyMatchQueueEntry) {
            Party party = ((PartyMatchQueueEntry) entry).getParty();
            partyQueueCache.remove(party);
            refreshQueueDisplay(party);
        }
    }

    public QueueDisplayData getQueueDisplayData(Player player) {
        SoloMatchQueueEntry soloEntry = getQueueEntry(player.getUniqueId());

        if (soloEntry != null) {
            return new QueueDisplayData(soloEntry.getQueue().getKitType(), soloEntry.getQueue().isRanked());
        }

        Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);

        if (party == null) {
            return null;
        }

        PartyMatchQueueEntry partyEntry = getQueueEntry(party);

        if (partyEntry == null) {
            return null;
        }

        return new QueueDisplayData(partyEntry.getQueue().getKitType(), partyEntry.getQueue().isRanked());
    }

    public static final int MAX_QUEUE_SUFFIX_LENGTH = 16;
    private static final int MAX_QUEUE_KIT_LABEL_LENGTH = MAX_QUEUE_SUFFIX_LENGTH - 4; // §x + [ + ]

    public String getQueueSuffix(Player player) {
        QueueDisplayData queueDisplayData = getQueueDisplayData(player);

        if (queueDisplayData == null) {
            return "";
        }

        return formatQueueSuffix(queueDisplayData.getKitType(), queueDisplayData.isRanked());
    }

    public static String formatQueueSuffix(KitType kitType, boolean ranked) {
        String label = compactQueueKitLabel(kitType);
        return (ranked ? ChatColor.RED : ChatColor.AQUA) + "[" + label + "]";
    }

    private static String compactQueueKitLabel(KitType kitType) {
        String clean = getCleanKitDisplayName(kitType);
        if (clean.length() <= MAX_QUEUE_KIT_LABEL_LENGTH) {
            return clean;
        }
        if (kitType != null && kitType.isFireballFight()) {
            return "Fireball";
        }
        String noSpaces = clean.replace(" ", "");
        if (noSpaces.length() <= MAX_QUEUE_KIT_LABEL_LENGTH) {
            return noSpaces;
        }
        int end = MAX_QUEUE_KIT_LABEL_LENGTH;
        if (end > 0 && end < noSpaces.length()
                && Character.isHighSurrogate(noSpaces.charAt(end - 1))
                && Character.isLowSurrogate(noSpaces.charAt(end))) {
            end--;
        }
        return noSpaces.substring(0, end);
    }

    public static String getCleanKitDisplayName(KitType kitType) {
        if (kitType == null) {
            return "";
        }

        String displayName = kitType.getDisplayName();

        if (displayName == null) {
            return kitType.getId();
        }

        String translated = ChatColor.translateAlternateColorCodes('&', displayName);
        String stripped = ChatColor.stripColor(translated);

        if (stripped == null || stripped.trim().isEmpty()) {
            return kitType.getId();
        }

        return stripped.trim();
    }

    private void refreshQueueDisplay(Party party) {
        for (UUID member : party.getMembers()) {
            refreshQueueDisplay(Bukkit.getPlayer(member));
        }
    }

    private void refreshQueueDisplay(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }

        FrozenNametagHandler.reloadPlayer(player);
        FrozenNametagHandler.reloadOthersFor(player);
    }

    private void applyPostMatchRequeueQueueItems(Player player, boolean ranked, int requeueSlot) {
        Match expectedMatch = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        SoloMatchQueueEntry expectedEntry = getQueueEntry(player.getUniqueId());
        boolean keepReturnToLobbyItem = PostMatchItems.hasReturnToLobbyItem(player);
        QueueItems.clearPostMatchRequeueItems(player);

        if (keepReturnToLobbyItem) {
            PostMatchItems.applyReturnToLobbyItemInDefaultSlot(player);
        }

        player.updateInventory();

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (!player.isOnline() || getQueueEntry(player.getUniqueId()) != expectedEntry
                    || MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player) != expectedMatch
                    || !isInPostMatchState(player)) {
                return;
            }

            QueueItems.applyPostMatchSoloQueueItemsKeepingRematch(player, ranked, requeueSlot);
        }, REQUEUE_LEAVE_QUEUE_DELAY_TICKS);
    }

    @Getter
    public static final class QueueDisplayData {
        private final KitType kitType;
        private final boolean ranked;

        private QueueDisplayData(KitType kitType, boolean ranked) {
            this.kitType = kitType;
            this.ranked = ranked;
        }
    }

}
