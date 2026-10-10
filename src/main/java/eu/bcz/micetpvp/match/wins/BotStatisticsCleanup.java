package eu.bcz.micetpvp.match.wins;

import org.bson.Document;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Repeatable cleanup for identities confirmed after the initial win migration. */
public final class BotStatisticsCleanup {
    public enum Source {
        MATCHES("matches"), STATISTICS("playerStatistics");
        public final String collection;
        Source(String collection) { this.collection = collection; }
    }

    public interface Store {
        Stream<Document> rows(Source source);
        /** Back up the complete current document durably before deleting its exact snapshot. */
        boolean backupAndDelete(Source source, UUID uuid);
        default void prepare(Set<UUID> bots) { }
    }

    public static final class Report {
        public long checkedPlayers, botPlayers, removedMatches, removedStatistics, deletedQualifications, invalidIds;
        public final Set<UUID> bots = new LinkedHashSet<>();
    }

    public Report run(Store store, MatchWinMigration.Qualifications qualifications, Predicate<UUID> identities) {
        Report report = new Report();
        Set<UUID> players = new LinkedHashSet<>();
        for (Source source : Source.values()) {
            try (Stream<Document> rows = store.rows(source)) {
                rows.forEach(document -> {
                    try { players.add(UUID.fromString(document.getString("_id"))); }
                    catch (RuntimeException invalidId) { report.invalidIds++; }
                });
            }
        }
        players.addAll(qualifications.players());
        // A failed registry lookup cannot silently authorize deletion or count a bot as human.
        Set<UUID> bots = new LinkedHashSet<>();
        for (UUID player : players) {
            if (identities.test(player)) bots.add(player);
            report.checkedPlayers++;
        }
        report.botPlayers = bots.size();
        report.bots.addAll(bots);
        store.prepare(bots);
        for (UUID bot : bots) {
            if (store.backupAndDelete(Source.MATCHES, bot)) report.removedMatches++;
            if (store.backupAndDelete(Source.STATISTICS, bot)) report.removedStatistics++;
            qualifications.delete(bot);
            report.deletedQualifications++;
        }
        return report;
    }
}
