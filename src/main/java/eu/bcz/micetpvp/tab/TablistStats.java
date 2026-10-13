package eu.bcz.micetpvp.tab;

import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

final class TablistStats {
    enum Scene { LOBBY, DUEL, TEAM, FFA, EVENT }

    private TablistStats() { }

    static Scene scene(Match match, boolean activeEvent) {
        if (match == null) return activeEvent ? Scene.EVENT : Scene.LOBBY;
        if (match.getContext().isPartyFfa() || match.getTeams().size() != 2) return Scene.FFA;
        for (MatchTeam team : match.getTeams()) {
            if (team.getAllMembers().size() != 1) return Scene.TEAM;
        }
        return Scene.DUEL;
    }

    static String accuracy(double thrown, double missed) {
        if (thrown <= 0 || !Double.isFinite(thrown) || !Double.isFinite(missed)) return "N/A";
        double fraction = Math.max(0, Math.min(1, missed / thrown));
        return (100 - (int) (fraction * 100)) + "%";
    }

    static double sum(Map<UUID, ? extends Number> values, Collection<UUID> members) {
        double total = 0;
        for (UUID member : members) {
            Number value = values.get(member);
            if (value != null) total += value.doubleValue();
        }
        return total;
    }
}
