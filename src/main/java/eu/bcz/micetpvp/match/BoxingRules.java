package eu.bcz.micetpvp.match;

import java.util.Locale;
import java.util.UUID;
import eu.bcz.micetpvp.kittype.KitType;

public final class BoxingRules {

    public static final int HIT_LIMIT = 100;

    private BoxingRules() {
    }

    public static boolean isBoxing(Match match) {
        return match != null && isBoxingKit(match.getKitType());
    }

    public static boolean isBoxingKit(KitType kit) {
        return kit != null && kit.getId() != null
                && kit.getId().toUpperCase(Locale.ROOT).contains("BOXING");
    }

    /**
     * Returns how many more valid hits the target can receive before losing.
     * Boxing normally has one opponent. Taking the highest opposing hit count
     * also keeps the display meaningful if a Boxing kit is used by teams.
     */
    public static int getHitsRemaining(Match match, UUID targetUuid) {
        if (!isBoxing(match) || targetUuid == null) {
            return HIT_LIMIT;
        }

        MatchTeam targetTeam = match.getTeam(targetUuid);
        if (targetTeam == null) {
            return HIT_LIMIT;
        }

        int highestOpponentHits = 0;
        for (MatchTeam team : match.getTeams()) {
            if (team == targetTeam) {
                continue;
            }

            for (UUID opponentUuid : team.getAllMembers()) {
                highestOpponentHits = Math.max(highestOpponentHits,
                        match.getTotalHits().getOrDefault(opponentUuid, 0));
            }
        }

        return Math.max(0, HIT_LIMIT - highestOpponentHits);
    }
}
