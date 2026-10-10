package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.postmatchinv.menu.PostMatchMenu;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class MatchHistoryService {
    private static final int CACHE_LIMIT = 512;
    private final MicetPvP plugin;
    private final MatchHistoryRepository repository;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "MicetPvP-MatchHistory");
        thread.setDaemon(true);
        return thread;
    });
    private final Object lock = new Object();
    // Documents contain only immutable strings/dates/lists. Ownership edits replace the document.
    private final Map<String, Document> cache = new LinkedHashMap<>();
    private final Map<String, Document> pending = new LinkedHashMap<>();
    private final Map<String, Document> memoryOnly = new LinkedHashMap<>();
    // Accessed only on the server thread.
    private final Map<UUID, UUID> requests = new HashMap<>();
    private final Map<UUID, UUID> latestViewed = new HashMap<>();
    private final AtomicBoolean flushQueued = new AtomicBoolean();
    private volatile boolean closing;
    private boolean indexesReady;

    public MatchHistoryService(MicetPvP plugin) {
        this.plugin = plugin;
        repository = new MatchHistoryRepository(plugin.getMongoDatabase().getCollection("matchHistory"));
        worker.scheduleWithFixedDelay(this::flushPending, 0, 30, TimeUnit.SECONDS);
    }

    public MatchHistoryRecord record(Match match) {
        boolean botMatch = eu.bcz.micetpvp.match.wins.MatchResultSnapshot.capture(match).hasBots(
                eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy::isBot);
        MatchHistoryRecord record = new MatchHistoryRecord(match);
        Set<String> participants = new LinkedHashSet<>();
        for (List<UUID> team : record.getTeams()) for (UUID member : team) participants.add(member.toString());
        List<String> owners = new ArrayList<>();
        for (String member : participants) {
            if (!eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(UUID.fromString(member))
                    && !match.getContext().isBotParticipant(UUID.fromString(member))) owners.add(member);
        }
        List<String> spectators = new ArrayList<>();
        for (UUID spectator : match.getSpectators()) {
            if (!participants.contains(spectator.toString())
                    && !eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(spectator)) spectators.add(spectator.toString());
        }
        // Bukkit item serialization happens here, on the server thread.
        Document document = new Document("_id", record.getMatchId().toString())
                .append("endedAt", new Date(record.getEndedAt())).append("expiresAt", new Date(record.getExpiresAt()))
                .append("participants", new ArrayList<>(participants)).append("owners", owners)
                .append("spectators", spectators).append("botMatch", botMatch)
                .append("payload", MicetPvP.getGson().toJson(record));
        synchronized (lock) {
            cache.put(document.getString("_id"), document);
            if (botMatch) memoryOnly.put(document.getString("_id"), document);
            else pending.put(document.getString("_id"), document);
            trimMemory();
        }
        for (String member : owners) latestViewed.put(UUID.fromString(member), record.getMatchId());
        for (String spectator : spectators) latestViewed.put(UUID.fromString(spectator), record.getMatchId());
        if (!botMatch && !closing && flushQueued.compareAndSet(false, true)) {
            worker.execute(() -> {
                try { flushPending(); } finally { flushQueued.set(false); }
            });
        }
        return record;
    }

    private void trimMemory() {
        Map<String, Document> all = new LinkedHashMap<>(cache);
        all.putAll(pending);
        all.putAll(memoryOnly);
        HistoryDocuments.trim(all, System.currentTimeMillis());
        for (String id : new ArrayList<>(pending.keySet())) {
            if (all.containsKey(id)) pending.put(id, all.get(id)); else pending.remove(id);
        }
        cache.clear();
        cache.putAll(all);
        while (cache.size() > CACHE_LIMIT) cache.remove(cache.keySet().iterator().next());
        memoryOnly.keySet().retainAll(cache.keySet());
        for (String id : new ArrayList<>(memoryOnly.keySet())) memoryOnly.put(id, cache.get(id));
    }

    private Document remember(Document document) {
        if (document == null) return null;
        synchronized (lock) {
            String id = document.getString("_id");
            Document existing = cache.get(id);
            if (existing != null) {
                List<String> owners = new ArrayList<>(HistoryDocuments.ids(document, "owners"));
                owners.retainAll(HistoryDocuments.ids(existing, "owners"));
                document = new Document(document).append("owners", owners);
            }
            cache.put(id, document);
            if (pending.containsKey(id)) pending.put(id, document);
            if (memoryOnly.containsKey(id)) memoryOnly.put(id, document);
            trimMemory();
            return cache.get(id);
        }
    }

    private void flushPending() {
        try {
            if (!indexesReady) {
                repository.createIndexes();
                indexesReady = true;
            }
            List<Document> documents;
            synchronized (lock) {
                trimMemory();
                documents = new ArrayList<>(pending.values());
            }
            documents.sort(HistoryDocuments.NEWEST_FIRST);
            for (Document document : documents) {
                if (BotHistoryPolicy.shouldPersist(document)) repository.save(document);
                synchronized (lock) { pending.remove(document.getString("_id"), document); }
            }
        } catch (Exception error) {
            plugin.getLogger().log(Level.WARNING, "Match history save failed; pending records will be retried.", error);
        }
    }

    private List<Document> recent(UUID owner) {
        long now = System.currentTimeMillis();
        Map<String, Document> documents = new LinkedHashMap<>();
        try {
            for (Document document : repository.recent(owner, now)) {
                Document remembered = remember(document);
                if (remembered != null) documents.put(remembered.getString("_id"), remembered);
            }
        } catch (RuntimeException error) {
            synchronized (lock) {
                if (HistoryDocuments.recent(memoryOnly.values(), owner, now).isEmpty()) throw error;
            }
        }
        synchronized (lock) {
            trimMemory();
            documents.putAll(pending);
            documents.putAll(memoryOnly);
        }
        return HistoryDocuments.recent(documents.values(), owner, now);
    }

    public void openHistory(Player player) {
        UUID viewer = player.getUniqueId();
        request(player, () -> recent(viewer), documents -> {
            List<MatchHistoryRecord> records = new ArrayList<>();
            for (Document document : documents) {
                document = remember(document);
                if (HistoryDocuments.canView(document, viewer, System.currentTimeMillis())) {
                    records.add(decode(document));
                }
            }
            new MatchHistoryMenu(records).openMenu(player);
        });
    }

    public void openRecord(Player player, UUID matchId, UUID target) {
        UUID viewer = player.getUniqueId();
        synchronized (lock) {
            trimMemory();
            Document document = memoryOnly.get(matchId.toString());
            if (document == null) document = pending.get(matchId.toString());
            if (document != null) {
                cancelRequest(viewer);
                showRecord(player, document, target);
                return;
            }
        }
        request(player, () -> {
            Document document = remember(repository.find(matchId));
            if (!HistoryDocuments.canView(document, viewer, System.currentTimeMillis())) return null;
            if (HistoryDocuments.ids(document, "participants").contains(viewer.toString())) {
                boolean retained = recent(viewer).stream().anyMatch(d -> d.getString("_id").equals(matchId.toString()));
                if (!retained) return null;
            }
            return document;
        }, document -> showRecord(player, document, target));
    }

    public void openLatest(Player player, UUID target) {
        UUID viewer = player.getUniqueId();
        UUID id = latestViewed.get(viewer);
        if (id != null) {
            openRecord(player, id, target);
        } else {
            request(player, () -> recent(viewer), documents ->
                    showRecord(player, documents.isEmpty() ? null : documents.get(0), target));
        }
    }

    private void showRecord(Player player, Document document, UUID target) {
        // A match may have ended after the worker read this document. Reconcile
        // its ownership with the latest cache before granting access on the tick thread.
        document = remember(document);
        if (!HistoryDocuments.canView(document, player.getUniqueId(), System.currentTimeMillis())) {
            unavailable(player);
            return;
        }
        MatchHistoryRecord record = decode(document);
        if (!record.getPlayers().containsKey(target)) {
            player.sendMessage(ChatColor.RED + "该玩家的比赛数据不可用。");
            return;
        }
        new PostMatchMenu(record, target).openMenu(player);
    }

    private MatchHistoryRecord decode(Document document) {
        return MicetPvP.getGson().fromJson(document.getString("payload"), MatchHistoryRecord.class);
    }

    private <T> void request(Player player, Supplier<T> load, Consumer<T> display) {
        if (closing) return;
        UUID viewer = player.getUniqueId();
        UUID token = UUID.randomUUID();
        Inventory previousInventory = player.getOpenInventory().getTopInventory();
        requests.put(viewer, token);
        worker.execute(() -> {
            try {
                T value = load.get();
                deliver(() -> {
                    if (!player.isOnline() || !token.equals(requests.get(viewer))) return;
                    requests.remove(viewer);
                    if (player.getOpenInventory().getTopInventory() != previousInventory) return;
                    try { display.accept(value); } catch (Exception error) {
                        plugin.getLogger().log(Level.WARNING, "Unable to read match history snapshot.", error);
                        unavailable(player);
                    }
                });
            } catch (Exception error) {
                plugin.getLogger().log(Level.WARNING, "Unable to load match history.", error);
                deliver(() -> {
                    if (player.isOnline() && token.equals(requests.get(viewer))) {
                        requests.remove(viewer);
                        player.sendMessage(ChatColor.RED + "比赛记录暂时无法加载，请稍后重试。");
                    }
                });
            }
        });
    }

    private void deliver(Runnable runnable) {
        if (!closing && plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, runnable);
    }

    public void removeBotRecords(UUID bot) {
        synchronized (lock) {
            cache.values().removeIf(d -> BotHistoryPolicy.participants(d).contains(bot));
            pending.values().removeIf(d -> BotHistoryPolicy.participants(d).contains(bot));
            memoryOnly.values().removeIf(d -> BotHistoryPolicy.participants(d).contains(bot));
        }
    }

    public void cancelRequest(UUID viewer) { requests.remove(viewer); }

    public void forgetViewer(UUID viewer) {
        cancelRequest(viewer);
        latestViewed.remove(viewer);
    }

    public static void unavailable(Player player) {
        player.sendMessage(ChatColor.RED + "比赛记录已过期或已被移除。");
    }

    public void shutdown() {
        closing = true;
        requests.clear();
        worker.execute(this::flushPending);
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) worker.shutdownNow();
        } catch (InterruptedException error) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
        synchronized (lock) {
            if (!pending.isEmpty()) plugin.getLogger().severe("Could not save " + pending.size()
                    + " match history records before shutdown; check MongoDB connectivity.");
        }
    }
}
