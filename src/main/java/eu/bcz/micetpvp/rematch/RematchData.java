package eu.bcz.micetpvp.rematch;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.kittype.KitType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@ToString
public final class RematchData {

    @Getter
    private final UUID sender;
    @Getter
    private final UUID target;
    @Getter
    private final KitType kitType;
    @Getter
    private final Instant expiresAt;
    @Getter
    private final String arenaName;

    @Getter private final java.util.Set<String> mapRange;
    @Getter private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
    @Getter private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;

    // 追踪重赛请求状态，用于在物品栏刷新时保持正确的物品显示
    @Getter
    @Setter
    private boolean sentRequest = false; // 我方是否已发送重赛请求
    @Getter
    @Setter
    private boolean receivedRequest = false; // 我方是否已收到对方的重赛请求

    RematchData(UUID sender, UUID target, KitType kitType, int durationSeconds, String arenaName) {
        this(sender, target, kitType, durationSeconds, arenaName, null);
    }
    RematchData(UUID sender, UUID target, KitType kitType, int durationSeconds, String arenaName, java.util.Set<String> range) {
        this(sender, target, kitType, durationSeconds, arenaName, range, null);
    }
    RematchData(UUID sender, UUID target, KitType kitType, int durationSeconds, String arenaName,
            java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(sender, target, kitType, durationSeconds, arenaName, range, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    RematchData(UUID sender, UUID target, KitType kitType, int durationSeconds, String arenaName,
            java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        this.mapRange = eu.bcz.micetpvp.preference.PlayerPreferences.snapshot(range);
        this.kbSelection = kbSelection;
        this.buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
        this.sender = Preconditions.checkNotNull(sender, "sender");
        this.target = Preconditions.checkNotNull(target, "target");
        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.expiresAt = Instant.now().plusSeconds(durationSeconds);
        this.arenaName = Preconditions.checkNotNull(arenaName, "arenaName");
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public int getSecondsUntilExpiration() {
        return (int) ChronoUnit.SECONDS.between(Instant.now(), expiresAt);
    }

}
