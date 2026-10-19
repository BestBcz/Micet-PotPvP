package eu.bcz.micetpvp.duel;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.duel.listener.DuelListener;
import eu.bcz.micetpvp.party.Party;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class DuelHandler {

    public static final int DUEL_INVITE_TIMEOUT_SECONDS = 30;

    // this does mean lookups are O(n), but unlike matches or parties
    // there are isn't enough volume + frequency to become an issue
    private Set<DuelInvite> activeInvites = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public DuelHandler() {
        Bukkit.getPluginManager().registerEvents(new DuelListener(), MicetPvP.getInstance());
        Bukkit.getScheduler().runTaskTimer(MicetPvP.getInstance(), this::removeExpiredInvites, 20, 20);
    }

    public void insertInvite(DuelInvite invite) {
        if (activeInvites.add(invite)) refreshPlayers(Collections.singleton(invite));
    }

    public void removeInvite(DuelInvite invite) {
        if (activeInvites.remove(invite)) refreshPlayers(Collections.singleton(invite));
    }

    public boolean isActiveInvite(DuelInvite invite) {
        return invite != null && !invite.isExpired() && activeInvites.contains(invite);
    }

    void removeExpiredInvites() {
        removeInvitesMatching(DuelInvite::isExpired);
    }

    private void removeInvitesMatching(Predicate<DuelInvite> predicate) {
        Set<DuelInvite> removed = new HashSet<>();
        for (DuelInvite invite : activeInvites) {
            if (predicate.test(invite) && activeInvites.remove(invite)) removed.add(invite);
        }
        refreshPlayers(removed);
    }

    private void refreshPlayers(Set<DuelInvite> invites) {
        if (MicetPvP.getInstance().getPostMatchItemController() == null) return;
        Set<UUID> players = new HashSet<>();
        for (DuelInvite invite : invites) {
            if (invite instanceof PlayerDuelInvite) {
                players.add(((PlayerDuelInvite) invite).getSender());
                players.add(((PlayerDuelInvite) invite).getTarget());
            }
        }
        players.forEach(MicetPvP.getInstance().getPostMatchItemController()::refreshLater);
    }

    public void removeInvitesTo(Player player) {
        removeInvitesMatching(i ->
            i instanceof PlayerDuelInvite &&
            ((PlayerDuelInvite) i).getTarget().equals(player.getUniqueId())
        );
    }

    public void removeInvitesFrom(Player player) {
        removeInvitesMatching(i ->
            i instanceof PlayerDuelInvite &&
            ((PlayerDuelInvite) i).getSender().equals(player.getUniqueId())
        );
    }

    public void removeInvitesTo(Party party) {
        removeInvitesMatching(i ->
            i instanceof PartyDuelInvite &&
            ((PartyDuelInvite) i).getTarget() == party
        );
    }

    public void removeInvitesFrom(Party party) {
        removeInvitesMatching(i ->
            i instanceof PartyDuelInvite &&
            ((PartyDuelInvite) i).getSender() == party
        );
    }

    public PartyDuelInvite findInvite(Party sender, Party target) {
        for (DuelInvite invite : activeInvites) {
            if (invite instanceof PartyDuelInvite && !invite.isExpired()) {
                PartyDuelInvite partyInvite = (PartyDuelInvite) invite;

                if (partyInvite.getSender() == sender && partyInvite.getTarget() == target) {
                    return partyInvite;
                }
            }
        }

        return null;
    }

    public PlayerDuelInvite findInvite(Player sender, Player target) {
        for (DuelInvite invite : activeInvites) {
            if (invite instanceof PlayerDuelInvite && !invite.isExpired()) {
                PlayerDuelInvite playerInvite = (PlayerDuelInvite) invite;

                if (playerInvite.getSender().equals(sender.getUniqueId()) && playerInvite.getTarget().equals(target.getUniqueId())) {
                    return playerInvite;
                }
            }
        }

        return null;
    }

}
