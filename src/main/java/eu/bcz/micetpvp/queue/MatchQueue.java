package eu.bcz.micetpvp.queue;

import com.google.common.base.Joiner;
import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.bcz.micetpvp.elo.EloHandler;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import lombok.Getter;

public final class MatchQueue {

    @Getter private final KitType kitType;
    @Getter private final boolean ranked;
    private final List<MatchQueueEntry> entries = new CopyOnWriteArrayList<>();

    MatchQueue(KitType kitType, boolean ranked) {
        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.ranked = ranked;
    }

    void tick() {
        // we clone so we can remove entries from our working set
        // (sometimes matches fail to create [ex no maps open] and
        // we should retry)
        List<MatchQueueEntry> entriesCopy = new ArrayList<>(entries);
        if (eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(kitType)) {
            for (MatchQueueEntry entry : new ArrayList<>(entriesCopy)) {
                if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validateQueue(kitType, entry.getKbSelection(), null)) {
                    entriesCopy.remove(entry);
                    entries.remove(entry);
                    MicetPvP.getInstance().getQueueHandler().removeFromQueueCache(entry);
                    for (java.util.UUID uuid : entry.getMembers()) {
                        org.bukkit.entity.Player player = org.bukkit.Bukkit.getPlayer(uuid);
                        if (player != null) player.sendMessage(ChatColor.RED + "Selected KB is unavailable for public matchmaking. You left the queue.");
                    }
                }
            }
        }
        EloHandler eloHandler = MicetPvP.getInstance().getEloHandler();

        // ranked match algorithm requires entries are in
        // order by elo. There's no reason we only do this for ranked
        // matches aside from performance
        if (ranked) {
            entriesCopy.sort(Comparator.comparing(e -> eloHandler.getElo(e.getMembers(), kitType)));
        }

        while (entriesCopy.size() >= 2) {
            MatchQueueEntry a = entriesCopy.remove(0);
            int partner = -1;
            int limit = eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(kitType) ? entriesCopy.size() : 1;
            for (int i = 0; i < limit; i++) {
                MatchQueueEntry candidate = entriesCopy.get(i);
                if (eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(kitType)
                        && !java.util.Objects.equals(a.getKbSelection(), candidate.getKbSelection())) continue;
                if (ranked) {
                    int aElo = eloHandler.getElo(a.getMembers(), kitType);
                    int bElo = eloHandler.getElo(candidate.getMembers(), kitType);
                    int window = Math.max(a.getWaitSeconds(), candidate.getWaitSeconds())
                            * QueueHandler.RANKED_WINDOW_GROWTH_PER_SECOND;
                    if (Math.abs(aElo - bElo) > window) continue;
                }
                partner = i;
                break;
            }
            if (partner >= 0) createMatchAndRemoveEntries(a, entriesCopy.remove(partner));
        }
    }

    public int countPlayersQueued() {
        int count = 0;

        for (MatchQueueEntry entry : entries) {
            count += entry.getMembers().size();
        }

        return count;
    }

    void addToQueue(MatchQueueEntry entry) {
        entries.add(entry);
    }

    public int countPlayersQueued(eu.bcz.micetpvp.nomisplace.KbSelection selection) {
        int count = 0;
        for (MatchQueueEntry entry : entries) {
            if (java.util.Objects.equals(selection, entry.getKbSelection())) count += entry.getMembers().size();
        }
        return count;
    }

    void removeFromQueue(MatchQueueEntry entry) {
        entries.remove(entry);
    }

    private void createMatchAndRemoveEntries(MatchQueueEntry entryA, MatchQueueEntry entryB) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();

        MatchTeam teamA = new MatchTeam(entryA.getMembers());
        MatchTeam teamB = new MatchTeam(entryB.getMembers());

        Match match = matchHandler.startMatch(
            ImmutableList.of(teamA, teamB),
            kitType,
            ranked,
            !ranked, // allowRematches is the inverse of ranked
            new eu.bcz.micetpvp.match.MatchContext(entryA instanceof PartyMatchQueueEntry
                    ? eu.bcz.micetpvp.match.MatchKind.PARTY_QUEUE
                    : eu.bcz.micetpvp.match.MatchKind.SOLO_QUEUE).withKbSelection(entryA.getKbSelection())
        );

        // only remove entries if match creation was successfull
        if (match != null) {
            queueHandler.removeFromQueueCache(entryA);
            queueHandler.removeFromQueueCache(entryB);

            String teamAElo = "";
            String teamBElo = "";

            if (ranked) {
                EloHandler eloHandler = MicetPvP.getInstance().getEloHandler();

                teamAElo = " (" + eloHandler.getElo(teamA.getAliveMembers(), kitType) + " ELO)";
                teamBElo = " (" + eloHandler.getElo(teamB.getAliveMembers(), kitType) + " ELO)";
            }

            String foundStart = ChatColor.WHITE + "Match found against: " + ChatColor.AQUA;

            teamA.messageAlive(foundStart + Joiner.on(", ").join(PatchedPlayerUtils.mapToNames(teamB.getAllMembers())) + teamBElo);
            teamB.messageAlive(foundStart + Joiner.on(", ").join(PatchedPlayerUtils.mapToNames(teamA.getAllMembers())) + teamAElo);
            
            entries.remove(entryA);
            entries.remove(entryB);
        }
    }

}
