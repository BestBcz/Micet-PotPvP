package eu.bcz.micetpvp.match.wins;

import com.mongodb.client.*;
import com.mongodb.client.result.DeleteResult;
import eu.bcz.micetpvp.Micet.botduel.BotUsernameRules;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class HistoricalBotStatisticsCleanupTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private final UUID human = UUID.randomUUID(), bot = UUID.randomUUID();
    private final Map<String, Map<String, Document>> records = new HashMap<>();
    private HistoricalBotStatisticsCleanup cleanup;
    private Path plans;
    private boolean failLegacyDeletion;
    private boolean failStatisticsDeletion;
    private final Predicate<String> matcher = name -> BotUsernameRules.matchesCurrent(name)
            || BotUsernameRules.matchesLegacy(name, "BUILDUHC") || BotUsernameRules.matchesLegacy(name, "NOMISPLACE");

    @Before public void setup() throws Exception {
        plans = temporary.newFolder("plans").toPath();
        records.put("matches", new LinkedHashMap<>());
        records.put("playerStatistics", new LinkedHashMap<>());
        records.put(MongoMatchWinStore.LEGACY, new LinkedHashMap<>());
        player(human, "HumanPlayer", 42L);
        player(bot, "BOT_BUILDUHCFR5", 500L);
        legacy("bot-match", bot, "BOT_BUILDUHCFR5", human, "HumanPlayer");
        legacy("human-match", human, "HumanPlayer", UUID.randomUUID(), "AnotherHuman");
        MongoDatabase database = mock(MongoDatabase.class);
        for (String name : records.keySet()) {
            MongoCollection<Document> collection = collection(name);
            when(database.getCollection(name)).thenReturn(collection);
        }
        cleanup = new HistoricalBotStatisticsCleanup(database, plans);
    }

    @Test public void clearsAllThreeHistoricalFormatsWithoutBackupsOrNewDatabaseData() throws Exception {
        UUID older = UUID.randomUUID(), current = UUID.randomUUID();
        player(older, "NOMISPLACEkVE", 100L); player(current, "_NLTXHR", 50L);
        Document audit = cleanup.audit(matcher, uuid -> false, Collections.emptySet());
        String id = audit.getString("id");
        assertEquals(3L, audit.getLong("count").longValue());
        try (Stream<String> entries = Files.lines(plans.resolve(id + ".jsonl"))) {
            entries.map(Document::parse).forEach(entry -> {
                assertFalse(entry.containsKey("matches"));
                assertFalse(entry.containsKey("playerStatistics"));
                assertNotNull(entry.get("fingerprints", Document.class));
            });
        }
        assertEquals(3, cleanup.show(id, 1).size());
        MatchWinMigrationTest.MemoryQualifications qualifications = new MatchWinMigrationTest.MemoryQualifications();
        qualifications.counts.put(human, 19L); qualifications.counts.put(bot, 500L);
        qualifications.counts.put(older, 100L); qualifications.counts.put(current, 50L);
        Document result = cleanup.apply(id, qualifications, Collections.emptySet());
        assertEquals(3L, result.getLong("cleaned").longValue());
        assertEquals(Collections.singleton(human.toString()), records.get("matches").keySet());
        assertEquals(Collections.singleton(human.toString()), records.get("playerStatistics").keySet());
        assertEquals(Collections.singletonMap(human, 19L), qualifications.counts);
        assertEquals(Long.valueOf(42), records.get("matches").get(human.toString()).getLong("wins"));
        assertFalse(Files.exists(plans.resolve(id + ".jsonl")));
        assertFalse(Files.exists(plans.resolve(id + ".csv")));
        assertFalse(Files.exists(plans.resolve(id + ".progress")));
        assertEquals(Collections.singleton("human-match"), records.get(MongoMatchWinStore.LEGACY).keySet());
        try (Stream<Path> files = Files.walk(temporary.getRoot().toPath())) {
            assertFalse(files.anyMatch(file -> file.getFileName().toString().contains("backup")));
        }
        assertEquals(result, cleanup.apply(id, qualifications, Collections.emptySet()));
    }

    @Test public void redisFailureResumesAfterBothMongoRowsWereDeleted() throws Exception {
        String id = cleanup.audit(matcher, uuid -> false, Collections.emptySet()).getString("id");
        MatchWinMigrationTest.MemoryQualifications qualifications = new MatchWinMigrationTest.MemoryQualifications();
        qualifications.counts.put(bot, 500L); qualifications.failDeleteOnce = bot;
        try { cleanup.apply(id, qualifications, Collections.emptySet()); fail("Redis failure must retain the plan"); }
        catch (IllegalStateException expected) { }
        assertFalse(records.get("matches").containsKey(bot.toString()));
        assertFalse(records.get("playerStatistics").containsKey(bot.toString()));
        assertTrue(Files.exists(plans.resolve(id + ".jsonl")));
        assertEquals(1L, cleanup.apply(id, qualifications, Collections.emptySet()).getLong("cleaned").longValue());
        assertFalse(qualifications.counts.containsKey(bot));
    }

    @Test public void onlineOrChangedCandidateIsRetainedAndHumanNameCanBeExcluded() {
        String id = cleanup.audit(matcher, uuid -> false, Collections.emptySet()).getString("id");
        Document result = cleanup.apply(id, new MatchWinMigrationTest.MemoryQualifications(), Collections.singleton(bot));
        assertEquals(1L, result.getLong("changed").longValue());
        assertTrue(records.get("matches").containsKey(bot.toString()));
        assertEquals(0L, cleanup.audit(matcher, uuid -> false, Collections.singleton(bot)).getLong("count").longValue());
        String changedId = cleanup.audit(matcher, uuid -> false, Collections.emptySet()).getString("id");
        records.get("matches").get(bot.toString()).put("wins", 501L);
        assertEquals(1L, cleanup.apply(changedId, new MatchWinMigrationTest.MemoryQualifications(), Collections.emptySet())
                .getLong("changed").longValue());
        assertTrue(records.get("playerStatistics").containsKey(bot.toString()));
    }

    @Test public void failedRegistryLookupCannotPublishAnIncompleteDeletionPlan() throws Exception {
        try {
            cleanup.audit(matcher, uuid -> { throw new IllegalStateException("registry unavailable"); }, Collections.emptySet());
            fail("Failed lookup must abort the audit");
        } catch (IllegalStateException expected) { }
        try (Stream<Path> files = Files.list(plans)) { assertEquals(0, files.count()); }
        assertEquals(2, records.get("matches").size());
        assertEquals(2, records.get("playerStatistics").size());
    }

    @Test public void legacyDeletionFailureRetainsPlanAndCanResumeAfterProfileDeletion() throws Exception {
        String id = cleanup.audit(matcher, uuid -> false, Collections.emptySet()).getString("id");
        failLegacyDeletion = true;
        try { cleanup.apply(id, new MatchWinMigrationTest.MemoryQualifications(), Collections.emptySet()); fail("Archive deletion must complete"); }
        catch (IllegalStateException expected) { }
        assertFalse(records.get("matches").containsKey(bot.toString()));
        assertTrue(records.get(MongoMatchWinStore.LEGACY).containsKey("bot-match"));
        assertTrue(Files.exists(plans.resolve(id + ".jsonl")));
        cleanup.apply(id, new MatchWinMigrationTest.MemoryQualifications(), Collections.emptySet());
        assertEquals(Collections.singleton("human-match"), records.get(MongoMatchWinStore.LEGACY).keySet());
    }

    @Test public void historicalBotWithNoCurrentProfileStillHasItsLegacyGamesRemoved() {
        records.get("matches").remove(bot.toString()); records.get("playerStatistics").remove(bot.toString());
        Document audit = cleanup.audit(matcher, uuid -> false, Collections.emptySet());
        assertEquals(1L, audit.getLong("count").longValue());
        cleanup.apply(audit.getString("id"), new MatchWinMigrationTest.MemoryQualifications(), Collections.emptySet());
        assertEquals(Collections.singleton("human-match"), records.get(MongoMatchWinStore.LEGACY).keySet());
    }

    @Test public void partialDocumentDeletionResumesUsingOnlyDurableIntent() throws Exception {
        String id = cleanup.audit(matcher, uuid -> false, Collections.emptySet()).getString("id");
        failStatisticsDeletion = true;
        try { cleanup.apply(id, new MatchWinMigrationTest.MemoryQualifications(), Collections.emptySet()); fail("Must report partial deletion"); }
        catch (IllegalStateException expected) { }
        assertFalse(records.get("matches").containsKey(bot.toString()));
        assertTrue(records.get("playerStatistics").containsKey(bot.toString()));
        String progress = new String(Files.readAllBytes(plans.resolve(id + ".progress")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(progress.contains(bot + " deleting"));
        assertEquals(1L, cleanup.apply(id, new MatchWinMigrationTest.MemoryQualifications(), Collections.emptySet()).getLong("cleaned").longValue());
        assertFalse(records.get("playerStatistics").containsKey(bot.toString()));
        assertEquals(Collections.singleton("human-match"), records.get(MongoMatchWinStore.LEGACY).keySet());
    }

    private void legacy(String id, UUID a, String aName, UUID b, String bName) {
        records.get(MongoMatchWinStore.LEGACY).put(id, new Document("_id", id).append("teams", Arrays.asList(
                new Document("allMembers", Arrays.asList(a.toString())), new Document("allMembers", Arrays.asList(b.toString()))))
                .append("postMatchPlayers", new Document(a.toString(), new Document("lastUsername", aName))
                        .append(b.toString(), new Document("lastUsername", bName))));
    }

    private void player(UUID uuid, String name, long wins) {
        records.get("matches").put(uuid.toString(), new Document("_id", uuid.toString()).append("wins", wins));
        records.get("playerStatistics").put(uuid.toString(), new Document("_id", uuid.toString())
                .append("lastUsername", name).append("GLOBAL", new Document("WINS", (double) wins)));
    }

    @SuppressWarnings("unchecked") private MongoCollection<Document> collection(String name) {
        Map<String, Document> values = records.get(name);
        MongoCollection<Document> collection = mock(MongoCollection.class);
        when(collection.find()).thenAnswer(call -> iterable(new ArrayList<>(values.values())));
        when(collection.find(any(Bson.class))).thenAnswer(call -> {
            Document filter = (Document) call.getArguments()[0];
            if (filter.containsKey("teams.allMembers")) {
                List<?> bots = (List<?>) filter.get("teams.allMembers", Document.class).get("$in");
                List<Document> matching = new ArrayList<>();
                for (Document row : values.values()) {
                    List<Document> teams = (List<Document>) row.get("teams");
                    if (teams.stream().anyMatch(team -> ((List<?>) team.get("allMembers")).stream().anyMatch(bots::contains))) matching.add(row);
                }
                return iterable(matching);
            }
            Document found = values.get(filter.getString("_id"));
            return iterable(found == null ? Collections.emptyList() : Collections.singletonList(found));
        });
        when(collection.deleteOne(any(Bson.class))).thenAnswer(call -> {
            Document filter = (Document) call.getArguments()[0];
            if (failLegacyDeletion && name.equals(MongoMatchWinStore.LEGACY)) {
                failLegacyDeletion = false; throw new IllegalStateException("archive storage unavailable");
            }
            if (failStatisticsDeletion && name.equals("playerStatistics")) {
                failStatisticsDeletion = false; throw new IllegalStateException("statistics storage unavailable");
            }
            Document current = values.get(filter.getString("_id"));
            List<?> equality = (List<?>) filter.get("$expr", Document.class).get("$eq");
            Document original = ((Document) equality.get(1)).get("$literal", Document.class);
            if (!original.equals(current)) return DeleteResult.acknowledged(0);
            values.remove(filter.getString("_id")); return DeleteResult.acknowledged(1);
        });
        doThrow(new AssertionError("No new database documents are allowed")).when(collection).insertOne(any(Document.class));
        return collection;
    }

    @SuppressWarnings("unchecked") private FindIterable<Document> iterable(List<Document> values) {
        FindIterable<Document> found = mock(FindIterable.class);
        when(found.projection(any(Bson.class))).thenReturn(found);
        when(found.batchSize(anyInt())).thenReturn(found);
        when(found.first()).thenReturn(values.isEmpty() ? null : values.get(0));
        when(found.iterator()).thenAnswer(call -> {
            Iterator<Document> iterator = values.iterator();
            MongoCursor<Document> cursor = mock(MongoCursor.class);
            when(cursor.hasNext()).thenAnswer(next -> iterator.hasNext());
            when(cursor.next()).thenAnswer(next -> iterator.next());
            doAnswer(next -> {
                iterator.forEachRemaining((java.util.function.Consumer<Document>) next.getArguments()[0]); return null;
            }).when(cursor).forEachRemaining(any(java.util.function.Consumer.class));
            return cursor;
        });
        return found;
    }
}
