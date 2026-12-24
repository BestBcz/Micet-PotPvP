package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.lobby.LobbyUtils;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.queue.SoloMatchQueueEntry;
import eu.bcz.micetpvp.rematch.RematchButtonState;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchSpectatorJoinEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Owns only ordinary solo post-match buttons; all access is on the server thread. */
public final class PostMatchItemController implements Listener {
    private static final long BUTTON_DELAY_TICKS = 10L;
    private final MicetPvP plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public PostMatchItemController(MicetPvP plugin) {
        this.plugin = plugin;
    }

    public boolean begin(Player player, Match match) {
        if (!supports(player, match)) return false;
        Session session = new Session(match);
        sessions.put(player.getUniqueId(), session);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!owns(player, session)) return;
            session.actionSlot = PostMatchItems.resolveRequeueSlot(player);
            session.ready = true;
            render(player, session);
        }, BUTTON_DELAY_TICKS);
        return true;
    }

    /** Returns true even before the first buttons are due, preventing spectator inventory clears. */
    public boolean refresh(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return false;
        if (!owns(player, session)) {
            sessions.remove(player.getUniqueId(), session);
            return false;
        }
        if (session.ready) render(player, session);
        return true;
    }

    public boolean queueJoined(Player player, SoloMatchQueueEntry entry, boolean delayButton) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null || !owns(player, session)) return false;
        session.queueEntry = entry;
        session.queueButtonReady = !delayButton;
        refresh(player);
        if (delayButton) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!owns(player, session) || session.queueEntry != entry
                        || plugin.getQueueHandler().getQueueEntry(player.getUniqueId()) != entry) return;
                session.queueButtonReady = true;
                if (session.ready) {
                    render(player, session);
                    player.getInventory().setHeldItemSlot(queueSlot(session));
                }
            }, BUTTON_DELAY_TICKS);
        } else if (session.ready) {
            player.getInventory().setHeldItemSlot(queueSlot(session));
        }
        return true;
    }

    /** Invitation changes must not reset an inventory belonging to a newer match or an event. */
    public void refreshLater(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) return;
        Match expected = plugin.getMatchHandler().getMatchPlayingOrSpectating(player);
        if (expected != null && expected.getState() != MatchState.ENDING) return;
        if (plugin.getEventManager() != null && plugin.getEventManager().isInEventArena(player)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || plugin.getMatchHandler().getMatchPlayingOrSpectating(player) != expected
                    || (plugin.getEventManager() != null && plugin.getEventManager().isInEventArena(player))) return;
            if (expected == null) {
                LobbyUtils.resetInventory(player);
            } else {
                refresh(player);
            }
        }, 2L);
    }

    public void forget(Player player) {
        sessions.remove(player.getUniqueId());
    }

    public void clear() {
        sessions.clear();
    }

    private boolean supports(Player player, Match match) {
        return match.getState() == MatchState.ENDING && match.getPreviousTeam(player.getUniqueId()) != null
                && match.getTeams().size() == 2
                && match.getTeams().stream().allMatch(team -> team.getAllMembers().size() == 1
                    && !BotStoragePolicy.hasBots(team.getAllMembers()))
                && (match.getContext().getKind() == MatchKind.GENERIC
                    || match.getContext().getKind() == MatchKind.SOLO_QUEUE)
                && !match.getContext().isPartyReplayable() && !match.getContext().isBotMatch()
                && !plugin.getPartyHandler().hasParty(player);
    }

    private boolean owns(Player player, Session session) {
        return sessions.get(player.getUniqueId()) == session && player.isOnline()
                && plugin.getMatchHandler().getMatchPlayingOrSpectating(player) == session.match
                && (plugin.getEventManager() == null || !plugin.getEventManager().isInEventArena(player))
                && supports(player, session.match);
    }

    private void render(Player player, Session session) {
        PlayerInventory inventory = player.getInventory();
        SoloMatchQueueEntry entry = plugin.getQueueHandler().getQueueEntry(player.getUniqueId());
        if (entry != session.queueEntry) {
            session.queueEntry = entry;
            session.queueButtonReady = true;
        }
        clearButtons(inventory);

        int actionSlot = entry == null ? session.actionSlot : queueSlot(session);
        int rematchSlot = session.actionSlot == 2 ? 3 : 2;
        if (entry == null) {
            inventory.setItem(actionSlot, QueueItems.REQUEUE_ITEM.clone());
        } else if (session.queueButtonReady) {
            if (actionSlot != 0) inventory.setItem(0, QueueItems.QUEUE_INVITE_ITEM.clone());
            inventory.setItem(actionSlot, (entry.getQueue().isRanked()
                    ? QueueItems.LEAVE_SOLO_RANKED_QUEUE_ITEM : QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM).clone());
        }

        RematchButtonState rematch = session.match.isAllowRematches()
                ? plugin.getRematchHandler().getButtonState(player) : RematchButtonState.NONE;
        if (rematch != RematchButtonState.NONE) inventory.setItem(rematchSlot, rematch.createItem());
        PostMatchItems.applyReturnToLobbyItem(player, actionSlot, rematchSlot);
        player.updateInventory();
    }

    private static int queueSlot(Session session) {
        // Keep the existing queued layout: the lobby button takes the last hotbar slot.
        return session.actionSlot == PostMatchItems.RETURN_TO_LOBBY_SLOT
                ? QueueItems.DEFAULT_SOLO_LEAVE_QUEUE_SLOT : session.actionSlot;
    }

    private static void clearButtons(PlayerInventory inventory) {
        for (int slot = 0; slot < inventory.getContents().length; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (QueueItems.isPostMatchActionItem(item)
                    || (item != null && item.isSimilar(QueueItems.QUEUE_INVITE_ITEM))) {
                inventory.setItem(slot, null);
            }
        }
    }

    @EventHandler
    public void onCountdown(MatchCountdownStartEvent event) {
        for (MatchTeam team : event.getMatch().getTeams()) {
            for (UUID uuid : team.getAllMembers()) {
                Session session = sessions.get(uuid);
                Player player = Bukkit.getPlayer(uuid);
                if (session != null && session.match != event.getMatch() && player != null
                        && plugin.getMatchHandler().getMatchPlayingOrSpectating(player) == event.getMatch()) {
                    sessions.remove(uuid, session);
                }
            }
        }
    }

    @EventHandler
    public void onSpectate(MatchSpectatorJoinEvent event) {
        Session session = sessions.get(event.getSpectator().getUniqueId());
        if (session != null && session.match != event.getMatch()
                && plugin.getMatchHandler().getMatchSpectating(event.getSpectator()) == event.getMatch()) {
            forget(event.getSpectator());
        }
    }

    @EventHandler
    public void onTerminate(MatchTerminateEvent event) {
        sessions.values().removeIf(session -> session.match == event.getMatch());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        forget(event.getPlayer());
    }

    private static final class Session {
        private final Match match;
        private boolean ready;
        private int actionSlot;
        private SoloMatchQueueEntry queueEntry;
        private boolean queueButtonReady;

        private Session(Match match) { this.match = match; }
    }
}
