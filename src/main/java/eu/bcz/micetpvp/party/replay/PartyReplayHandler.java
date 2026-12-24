package eu.bcz.micetpvp.party.replay;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;

import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.queue.QueueItems;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import java.util.*;

/** Main-thread runtime sessions indexed by stable party identity, shared by both opponents. */
public final class PartyReplayHandler {
    private static final PartyReplayHandler INSTANCE = new PartyReplayHandler();
    private final Map<UUID, PartyReplayData> sessions = new HashMap<>();
    public static PartyReplayHandler getInstance() { return INSTANCE; }

    public static Party findParty(UUID id) {
        for (Party party : MicetPvP.getInstance().getPartyHandler().getParties())
            if (party.getPartyId().equals(id)) return party;
        return null;
    }

    public boolean rosterMatches(MatchContext context) {
        for (Map.Entry<UUID, Set<UUID>> entry : context.getRosters().entrySet()) {
            Party party = findParty(entry.getKey());
            if (!context.matchesParty(party)) return false;
        }
        return true;
    }

    public void register(Match match) {
        MatchContext context = match.getContext();
        if (!context.isPartyReplayable() || !rosterMatches(context)) return;
        for (UUID id : context.getRosters().keySet()) invalidate(id);
        PartyReplayData data = new PartyReplayData(match);
        for (UUID id : context.getRosters().keySet()) sessions.put(id, data);
        // Some eliminated participants may already be back in the lobby when the match ends.
        // Wait one tick so endMatch captures combat inventories before adding action items.
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            for (UUID id : context.getRosters().keySet()) {
                if (sessions.get(id) != data) continue;
                for (UUID uuid : context.getRosters().get(id)) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player != null) refresh(player);
                }
            }
        }, 1L);
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> invalidate(data), 600L);
    }

    public void invalidate(UUID id) {
        PartyReplayData data = sessions.get(id);
        if (data != null) invalidate(data);
    }

    private void invalidate(PartyReplayData data) {
        boolean removed = false;
        for (UUID id : data.getContext().getRosters().keySet()) removed |= sessions.remove(id, data);
        if (!removed) return; // An older timeout must not clear a newer match's action items.
        for (Set<UUID> roster : data.getContext().getRosters().values())
            for (UUID uuid : roster) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null) refresh(player);
            }
    }

    public boolean hasReplay(Player player) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);
        if (party == null || !party.isLeader(player.getUniqueId())) return false;
        PartyReplayData data = sessions.get(party.getPartyId());
        return data != null && !data.isExpired() && rosterMatches(data.getContext());
    }

    public void refresh(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        if (match != null && match.getState() != MatchState.ENDING && match.getState() != MatchState.TERMINATED) return;
        if (BotDuelHandler.getInstance().isBotInMatch(player.getUniqueId())) return;
        QueueItems.clearPostMatchActionItems(player);
        if (hasReplay(player)) player.getInventory().setItem(2, QueueItems.REQUEUE_ITEM.clone());
        player.updateInventory();
    }

    public boolean validate(MatchContext context, Player initiator, UUID allowedPendingOwner) {
        if (!rosterMatches(context)) {
            initiator.sendMessage(ChatColor.RED + "Party roster changed. This replay/request has expired.");
            return false;
        }
        for (UUID id : context.getRosters().keySet()) {
            Party party = findParty(id);
            if (MicetPvP.getInstance().getQueueHandler().isQueued(party)
                    || (MicetPvP.getInstance().getEventManager() != null
                        && MicetPvP.getInstance().getEventManager().isInAnyEvent(party))) {
                initiator.sendMessage(ChatColor.RED + "A party is queued or in an event/tournament.");
                return false;
            }
            for (UUID uuid : party.getMembers()) {
                Player member = Bukkit.getPlayer(uuid);
                if (member == null || !member.isOnline()) {
                    initiator.sendMessage(ChatColor.RED + "A party member is offline.");
                    return false;
                }
                Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(member);
                if ((match != null && match.getState() != MatchState.ENDING && match.getState() != MatchState.TERMINATED)
                        || (match == null && !MicetPvP.getInstance().getLobbyHandler().isInLobby(member))
                        || MicetPvP.getInstance().getQueueHandler().isQueued(uuid)
                        || BotDuelHandler.getInstance().hasPendingParticipant(uuid, allowedPendingOwner)) {
                    initiator.sendMessage(ChatColor.RED + member.getName() + " is busy. Try again when everyone is available.");
                    return false;
                }
            }
        }
        return true;
    }

    public void replay(Player leader) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(leader);
        if (party == null || !party.isLeader(leader.getUniqueId())) {
            leader.sendMessage(ChatColor.RED + "Only the current party leader can replay.");
            return;
        }
        PartyReplayData data = sessions.get(party.getPartyId());
        if (data == null || data.isExpired() || !rosterMatches(data.getContext())) {
            invalidate(party.getPartyId());
            leader.sendMessage(ChatColor.RED + "Party replay has expired.");
            return;
        }
        if (!validate(data.getContext(), leader, null)) return;
        if (data.getContext().getKind() == MatchKind.PARTY_VS_PARTY) {
            if (data.getRequestedByPartyId() == null) {
                data.request(party.getPartyId());
                for (UUID id : data.getContext().getRosters().keySet())
                    findParty(id).message(ChatColor.AQUA + "Replay requested. The other party leader can accept with Play Again.");
                return;
            }
            if (data.getRequestedByPartyId().equals(party.getPartyId())) {
                leader.sendMessage(ChatColor.YELLOW + "Waiting for the other party leader...");
                return;
            }
        }
        KitType kit = KitType.byId(data.getKitTypeId());
        if (kit == null) { invalidate(data); return; }
        boolean started;
        if (data.getContext().isBotMatch()) {
            started = BotDuelHandler.getInstance().requestPartyReplay(leader, kit, data.getContext()) != null;
        } else {
            List<MatchTeam> teams = new ArrayList<>();
            for (List<UUID> team : data.getTeams()) teams.add(new MatchTeam(team));
            started = MicetPvP.getInstance().getMatchHandler().startMatch(teams, kit, false, false, data.getContext()) != null;
        }
        if (started) invalidate(data);
        else leader.sendMessage(ChatColor.RED + "Replay could not start. Check arena availability and try again.");
    }
}
