package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Restartable migration. No game writes may run until the completed marker is published. */
public final class MatchWinMigration {
    public interface Store {
        boolean completed();
        void archive();
        Stream<Document> legacyMatches();
        Stream<Document> playerStatistics();
        void replaceWins(Map<UUID, Long> wins);
        void deleteBotStatistics(UUID uuid);
        void phase(String phase);
        void complete(Report report);
        default void lock() { }
        default void heartbeat() { }
        default void unlock() { }
    }

    public interface Qualifications {
        Set<UUID> players();
        void set(UUID uuid, long wins);
        void delete(UUID uuid);
    }

    public static final class Report {
        public long matches, botMatches, malformedMatches, deletedBotStatistics;
        public boolean alreadyCompleted;
    }

    public Report run(Store store, Qualifications qualifications, Predicate<UUID> identities) {
        Report report = new Report();
        if (store.completed()) { report.alreadyCompleted = true; return report; }
        store.lock();
        try {
            return migrate(store, qualifications, identities, report);
        } finally { store.unlock(); }
    }

    private Report migrate(Store store, Qualifications qualifications, Predicate<UUID> identities, Report report) {
        store.archive();
        store.phase("counting");
        Map<UUID, Boolean> identitiesByPlayer = new HashMap<>();
        Predicate<UUID> bots = uuid -> identitiesByPlayer.computeIfAbsent(uuid, identities::test);
        Map<UUID, Long> totals = new LinkedHashMap<>();
        Map<UUID, Long> qualifying = new LinkedHashMap<>();
        Set<UUID> players = new LinkedHashSet<>();
        try (Stream<Document> documents = store.legacyMatches()) {
            Iterator<Document> cursor = documents.iterator();
            while (cursor.hasNext()) {
                Document document = cursor.next();
                report.matches++;
                if (report.matches % 500 == 0) store.heartbeat();
                MatchResultSnapshot result;
                try { result = decode(document); }
                catch (IllegalArgumentException error) { report.malformedMatches++; continue; }
                players.addAll(result.participants());
                // Lookup failures propagate; they must not be mistaken for malformed data.
                if (result.hasBots(bots)) { report.botMatches++; continue; }
                for (UUID winner : result.winners()) {
                    totals.merge(winner, 1L, Long::sum);
                    if (result.isQualificationWin()) qualifying.merge(winner, 1L, Long::sum);
                }
            }
        }
        // Resolve every identity before replacing either set of counters.
        players.addAll(qualifications.players());
        List<UUID> statisticsBots = new ArrayList<>();
        try (Stream<Document> documents = store.playerStatistics()) {
            Iterator<Document> cursor = documents.iterator();
            while (cursor.hasNext()) {
                Document document = cursor.next();
                store.heartbeat();
                UUID uuid;
                try { uuid = UUID.fromString(document.getString("_id")); }
                catch (RuntimeException invalidId) { continue; }
                if (bots.test(uuid)) statisticsBots.add(uuid);
            }
        }
        for (UUID player : players) { store.heartbeat(); bots.test(player); }
        store.phase("writing-wins");
        store.replaceWins(totals);
        store.phase("writing-qualification");
        for (UUID player : players) {
            store.heartbeat();
            if (bots.test(player)) qualifications.delete(player);
            else qualifications.set(player, qualifying.getOrDefault(player, 0L));
        }
        store.phase("cleaning-bot-statistics");
        for (UUID bot : statisticsBots) {
            store.heartbeat(); store.deleteBotStatistics(bot); report.deletedBotStatistics++;
        }
        store.complete(report);
        return report;
    }

    static MatchResultSnapshot decode(Document document) {
        Object rawTeams = document.get("teams");
        Object rawWinner = document.get("winner");
        Object rawRanked = document.get("ranked");
        if (!(rawTeams instanceof List) || !(rawWinner instanceof Number) || !(rawRanked instanceof Boolean)) {
            throw new IllegalArgumentException("Missing legacy match fields");
        }
        List<Collection<UUID>> teams = new ArrayList<>();
        Set<UUID> allMembers = new HashSet<>();
        for (Object rawTeam : (List<?>) rawTeams) {
            if (!(rawTeam instanceof Document)) throw new IllegalArgumentException("Invalid team");
            Object rawMembers = ((Document) rawTeam).get("allMembers");
            if (!(rawMembers instanceof List) || ((List<?>) rawMembers).isEmpty()) {
                throw new IllegalArgumentException("Invalid members");
            }
            List<UUID> members = new ArrayList<>();
            for (Object member : (List<?>) rawMembers) {
                if (!(member instanceof String)) throw new IllegalArgumentException("Invalid UUID");
                UUID uuid = UUID.fromString((String) member);
                if (!allMembers.add(uuid)) throw new IllegalArgumentException("Duplicate participant");
                members.add(uuid);
            }
            teams.add(members);
        }
        double numericWinner = ((Number) rawWinner).doubleValue();
        int winner = ((Number) rawWinner).intValue();
        if (teams.size() < 2 || numericWinner != winner || winner < -1 || winner >= teams.size()) {
            throw new IllegalArgumentException("Invalid winner");
        }
        return new MatchResultSnapshot(teams, winner, (Boolean) rawRanked, false);
    }
}
