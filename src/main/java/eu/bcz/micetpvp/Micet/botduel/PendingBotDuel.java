package eu.bcz.micetpvp.Micet.botduel;

import java.util.Locale;
import java.util.UUID;

public final class PendingBotDuel {

    private final UUID playerUuid;
    private final String kitTypeId;
    private final BotDifficulty difficulty;
    private final int latencyMillis;
    private final String requestToken;
    private final long createdAtMillis;

    public PendingBotDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty, int latencyMillis,
            String requestToken) {
        this.playerUuid = playerUuid;
        this.kitTypeId = kitTypeId;
        this.difficulty = difficulty;
        this.latencyMillis = latencyMillis;
        this.requestToken = requestToken;
        this.createdAtMillis = System.currentTimeMillis();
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
        if (username == null || username.isEmpty()) {
            return false;
        }

        return username.toUpperCase(Locale.ROOT).endsWith(requestToken);
    }
}
