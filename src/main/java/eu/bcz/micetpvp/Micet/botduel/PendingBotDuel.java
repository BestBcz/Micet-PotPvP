package eu.bcz.micetpvp.Micet.botduel;

import java.util.Locale;
import java.util.UUID;

public final class PendingBotDuel {

    private final UUID playerUuid;
    private final String kitTypeId;
    private final BotDifficulty difficulty;
    private final String requestToken;

    public PendingBotDuel(UUID playerUuid, String kitTypeId, BotDifficulty difficulty, String requestToken) {
        this.playerUuid = playerUuid;
        this.kitTypeId = kitTypeId;
        this.difficulty = difficulty;
        this.requestToken = requestToken;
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

    public String getRequestToken() {
        return requestToken;
    }

    public boolean matchesBotUsername(String username) {
        if (username == null || username.isEmpty()) {
            return false;
        }

        return username.toUpperCase(Locale.ROOT).endsWith(requestToken);
    }
}
