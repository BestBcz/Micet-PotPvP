package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.builduhc.BuildUhcMode;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.nomisplace.KbSelection;

import java.util.Objects;

/** Immutable configuration snapshot for a single hosted Event or Tournament session. */
public final class EventOptions {

    private final int teamSize;
    private final String kitId;
    private final KitType kitType;
    private final KbSelection kbSelection;
    private final BuildUhcMode buildUhcMode;
    private final String skywarsType;
    private final int requiredTeams;

    private EventOptions(Builder builder) {
        this.teamSize = Math.max(1, builder.teamSize);
        this.kitId = builder.kitId;
        this.kitType = builder.kitType;
        this.kbSelection = builder.kbSelection;
        this.buildUhcMode = Objects.requireNonNull(builder.buildUhcMode, "buildUhcMode");
        this.skywarsType = builder.skywarsType;
        this.requiredTeams = Math.max(2, builder.requiredTeams);
    }

    public static Builder builder() {
        return new Builder();
    }

    public int getTeamSize() {
        return teamSize;
    }

    public boolean isDuos() {
        return teamSize == 2;
    }

    public String getKitId() {
        return kitId;
    }

    public KitType resolveKitType() {
        if (kitType != null) {
            return kitType;
        }
        return kitId == null ? null : KitType.byId(kitId);
    }

    public KbSelection getKbSelection() {
        return kbSelection;
    }

    public BuildUhcMode getBuildUhcMode() {
        return buildUhcMode;
    }

    public String getSkywarsType() {
        return skywarsType;
    }

    public int getRequiredTeams() {
        return requiredTeams;
    }

    public String formatShortSummary(EventType type) {
        StringBuilder sb = new StringBuilder();
        sb.append(teamSize).append("v").append(teamSize);
        if (type == EventType.SKYWARS && skywarsType != null && !skywarsType.isEmpty()) {
            sb.append(", ").append(skywarsType);
        } else if (kitId != null && !kitId.isEmpty()) {
            KitType resolved = resolveKitType();
            sb.append(", ").append(resolved != null ? resolved.getDisplayName() : kitId);
        }
        return sb.toString();
    }

    public static final class Builder {
        private int teamSize = 1;
        private String kitId;
        private KitType kitType;
        private KbSelection kbSelection;
        private BuildUhcMode buildUhcMode = BuildUhcMode.NORMAL;
        private String skywarsType;
        private int requiredTeams = 4;

        public Builder teamSize(int teamSize) {
            this.teamSize = teamSize;
            return this;
        }

        public Builder kitId(String kitId) {
            this.kitId = kitId;
            return this;
        }

        public Builder kit(KitType kit) {
            this.kitType = kit;
            this.kitId = kit == null ? null : kit.getId();
            return this;
        }

        public Builder kbSelection(KbSelection kbSelection) {
            this.kbSelection = kbSelection;
            return this;
        }

        public Builder buildUhcMode(BuildUhcMode buildUhcMode) {
            this.buildUhcMode = buildUhcMode == null ? BuildUhcMode.NORMAL : buildUhcMode;
            return this;
        }

        public Builder skywarsType(String skywarsType) {
            this.skywarsType = skywarsType;
            return this;
        }

        public Builder requiredTeams(int requiredTeams) {
            this.requiredTeams = requiredTeams;
            return this;
        }

        public EventOptions build() {
            return new EventOptions(this);
        }
    }
}
