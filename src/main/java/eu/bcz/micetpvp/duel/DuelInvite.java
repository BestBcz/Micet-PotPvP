package eu.bcz.micetpvp.duel;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.kittype.KitType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import lombok.Getter;

public abstract class DuelInvite<T> {

    @Getter private final java.util.Set<String> mapRange;
    @Getter private final T sender;
    @Getter private final T target;
    @Getter private final KitType kitType;
    @Getter private final Instant timeSent;
    @Getter private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
    @Getter private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;

    public DuelInvite(T sender, T target, KitType kitType) {
        this(sender, target, kitType, null);
    }

    public DuelInvite(T sender, T target, KitType kitType, java.util.Set<String> mapRange) {
        this(sender, target, kitType, mapRange, null);
    }
    public DuelInvite(T sender, T target, KitType kitType, java.util.Set<String> mapRange,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(sender, target, kitType, mapRange, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public DuelInvite(T sender, T target, KitType kitType, java.util.Set<String> mapRange,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        this.mapRange = eu.bcz.micetpvp.preference.PlayerPreferences.snapshot(mapRange);
        this.sender = Preconditions.checkNotNull(sender, "sender");
        this.target = Preconditions.checkNotNull(target, "target");
        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.timeSent = Instant.now();
        this.kbSelection = kbSelection;
        this.buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
    }

    public boolean isExpired() {
        long sentAgo = ChronoUnit.SECONDS.between(timeSent, Instant.now());
        return sentAgo > DuelHandler.DUEL_INVITE_TIMEOUT_SECONDS;
    }

}
