package eu.bcz.micetpvp.queue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import lombok.Getter;

public abstract class MatchQueueEntry {

    /**
     * {@link MatchQueue} this MatchQueueEntry is entered in
     */
    @Getter private final MatchQueue queue;

    /**
     * Time this MatchQueueEntry joined its {@link MatchQueue}
     */
    @Getter private final Instant timeJoined;
    @Getter private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
    @Getter private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;

    MatchQueueEntry(MatchQueue queue, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(queue, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    MatchQueueEntry(MatchQueue queue, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        this.queue = queue;
        this.kbSelection = kbSelection;
        this.buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
        this.timeJoined = Instant.now();
    }

    public abstract Set<UUID> getMembers();

    /**
     * Gets how long, in seconds, this MatchQueueEntry has been waiting in a queue
     * @return the duration, in seconds, this entry has been waiting in a queue
     */
    public int getWaitSeconds() {
        return (int) ChronoUnit.SECONDS.between(timeJoined, Instant.now());
    }

}
