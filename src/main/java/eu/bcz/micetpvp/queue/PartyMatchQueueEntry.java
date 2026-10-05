package eu.bcz.micetpvp.queue;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.party.Party;

import java.util.Set;
import java.util.UUID;

import lombok.Getter;

/**
 * Represents a {@link Party} waiting
 * in a {@link MatchQueue}
 */
public final class PartyMatchQueueEntry extends MatchQueueEntry {

    @Getter private final Party party;

    PartyMatchQueueEntry(MatchQueue queue, Party party) {
        this(queue, party, null);
    }
    PartyMatchQueueEntry(MatchQueue queue, Party party, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(queue, party, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    PartyMatchQueueEntry(MatchQueue queue, Party party, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        super(queue, kbSelection, mode);

        this.party = Preconditions.checkNotNull(party, "party");
    }

    @Override
    public Set<UUID> getMembers() {
        return party.getMembers();
    }

}
