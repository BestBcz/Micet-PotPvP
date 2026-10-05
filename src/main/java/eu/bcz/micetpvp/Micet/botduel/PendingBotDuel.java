package eu.bcz.micetpvp.Micet.botduel;

import java.util.UUID;

public final class PendingBotDuel {

    @lombok.Getter private final java.util.Set<String> mapRange;
    private final UUID playerUuid;
    private final String kitTypeId;
    private final BotDifficulty difficulty;
    private final int latencyMillis;
    private final String requestToken;
    private final long createdAtMillis;
    @lombok.Getter private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
    @lombok.Getter private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;

    public PendingBotDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty, int latencyMillis,
            String requestToken) {
        this(playerUuid, kitTypeId, difficulty, latencyMillis, requestToken, null);
    }
    public PendingBotDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty, int latencyMillis,
            String requestToken, java.util.Set<String> range) {
        this(playerUuid, kitTypeId, difficulty, latencyMillis, requestToken, range, null);
    }
    public PendingBotDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty, int latencyMillis,
            String requestToken, java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(playerUuid, kitTypeId, difficulty, latencyMillis, requestToken, range, kbSelection,
                eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }
    public PendingBotDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty, int latencyMillis,
            String requestToken, java.util.Set<String> range, eu.bcz.micetpvp.nomisplace.KbSelection kbSelection,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        this.mapRange = eu.bcz.micetpvp.preference.PlayerPreferences.snapshot(range);
        this.playerUuid = playerUuid;
        this.kitTypeId = kitTypeId;
        this.difficulty = difficulty;
        this.latencyMillis = latencyMillis;
        this.requestToken = requestToken;
        this.createdAtMillis = System.currentTimeMillis();
        this.kbSelection = kbSelection;
        this.buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public String getKitTypeId() {
        return kitTypeId;
    }

    public BotDifficulty getDifficulty() {
        return difficulty;
    }

    public int getLatencyMillis() {
        return latencyMillis;
    }

    public String getRequestToken() {
        return requestToken;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public boolean matchesBotUsername(String username) {
        return BotDuelHandler.getInstance().isBotUsername(username, requestToken);
    }
}
