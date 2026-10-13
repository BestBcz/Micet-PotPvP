package eu.bcz.micetpvp.tab;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import com.qrakn.morpheus.game.GameState;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kit.menu.editkit.EditKitMenu;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.BoxingRules;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchKind;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.bcz.micetpvp.queue.MatchQueueEntry;
import eu.revils.revilspvp.kt.menu.Menu;
import me.activated.core.api.player.PlayerData;
import me.activated.core.plugin.AquaCoreAPI;
import net.frozenorb.qlib.qLib;
import net.frozenorb.qlib.tab.FrozenTabHandler;
import net.frozenorb.qlib.tab.LayoutProvider;
import net.frozenorb.qlib.tab.TabLayout;
import net.frozenorb.qlib.tab.TabUtils;
import net.frozenorb.qlib.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.Potion;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;
import org.spigotmc.ProtocolInjector;
import net.minecraft.server.v1_7_R4.ChatSerializer;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;

/**
 * Bukkit state is read on the main thread. qLib's TabThread only consumes
 * preformatted immutable frames; it never walks a match or reads an inventory.
 */
public final class TablistHandler implements LayoutProvider, Listener {
    private final MicetPvP plugin;
    private final TablistSettings settings;
    private final ToIntFunction<Player> ping;
    private final ClickTracker clicks = new ClickTracker();
    private final Set<UUID> pendingHeaderClear = ConcurrentHashMap.newKeySet();
    private final Map<Match, Map<UUID, Integer>> finishedClicks = new IdentityHashMap<>();
    private volatile Map<UUID, TabFrame> frames = Collections.emptyMap();
    private volatile boolean running;
    private BukkitTask refreshTask;
    private long startedAt;

    public TablistHandler(MicetPvP plugin) {
        this(plugin, new TablistSettings(plugin.getConfig()), PlayerUtils::getPing);
    }

    TablistHandler(MicetPvP plugin, TablistSettings settings, ToIntFunction<Player> ping) {
        this.plugin = plugin;
        this.settings = settings;
        this.ping = ping;
    }

    public void enable() {
        if (!settings.enabled) return;
        if (qLib.getInstance() == null || !qLib.getInstance().isEnabled()
                || qLib.getInstance().getConfig().getBoolean("disableTab", false)) {
            plugin.getLogger().warning("Custom tablist requires qLib to be enabled with disableTab: false.");
            return;
        }
        running = true;
        startedAt = System.currentTimeMillis();
        refresh();
        FrozenTabHandler.setLayoutProvider(this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, settings.refreshTicks, settings.refreshTicks);
    }

    @Override
    public TabLayout provide(Player player) {
        if (!running) {
            // A frame already returned to TabThread can finish sending after
            // shutdown. Clear again on its next pass, before qLib resets it.
            if (pendingHeaderClear.remove(player.getUniqueId())) clearHeader(player);
            return null;
        }
        TabFrame frame = frames.get(player.getUniqueId());
        if (frame == null) return null;
        TabLayout layout = TabLayout.create(player);
        for (int x = 0; x < TabFrame.WIDTH; x++) {
            for (int y = 0; y < TabFrame.HEIGHT; y++) {
                layout.set(x, y, frame.text(x, y), frame.ping(x, y));
            }
        }
        // reset() in this qLib build resets cells, but not header/footer.
        layout.setHeader(frame.header);
        layout.setFooter(frame.footer);
        return layout;
    }

    void refresh() {
        if (!running) return;
        long now = System.currentTimeMillis();
        List<Player> humans = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!BotStoragePolicy.isBot(player.getUniqueId())) humans.add(player);
        }
        List<Player> publicPlayers = new ArrayList<>();
        int queued = 0;
        int fighting = 0;
        for (Player player : humans) {
            if (isPublic(player)) publicPlayers.add(player);
            if (queueEntry(player) != null) queued++;
            Match match = plugin.getMatchHandler().getMatchPlaying(player);
            if (match != null && (match.getState() == MatchState.COUNTDOWN
                    || match.getState() == MatchState.IN_PROGRESS)
                    && match.getTeam(player.getUniqueId()) != null) fighting++;
            clicks.count(player.getUniqueId(), now);
        }
        publicPlayers.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Player::getUniqueId));
        Map<UUID, TabFrame> updated = new HashMap<>();
        Set<Match> attached = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Player viewer : humans) {
            Match match = plugin.getMatchHandler().getMatchPlayingOrSpectating(viewer);
            if (match != null) attached.add(match);
            TabFrame.Builder frame = capture(viewer, match, TabUtils.is18(viewer),
                    publicPlayers.size(), queued, fighting, now);
            List<TabFrame.Entry> roster = new ArrayList<>();
            for (Player player : publicPlayers) {
                roster.add(new TabFrame.Entry(player.getName(), ping.applyAsInt(player),
                        player.getUniqueId().equals(viewer.getUniqueId())));
            }
            updated.put(viewer.getUniqueId(), frame.roster(roster, now - startedAt).build());
        }
        finishedClicks.keySet().retainAll(attached);
        frames = Collections.unmodifiableMap(updated);
    }

    TabFrame.Builder capture(Player viewer, Match match, boolean modern, int online,
                             int queued, int fighting, long now) {
        TabFrame.Builder frame = new TabFrame.Builder(modern, settings);
        Game game = match == null ? GameQueue.INSTANCE.getCurrentGame(viewer) : null;
        boolean activeEvent = game != null && game.getState() != GameState.ENDED
                && game.getPlayers().contains(viewer);
        switch (TablistStats.scene(match, activeEvent)) {
            case LOBBY:
                lobby(frame, viewer, online, queued, fighting);
                break;
            case EVENT:
                event(frame, viewer, game);
                break;
            case FFA:
                ffa(frame, viewer, match, now);
                break;
            default:
                versus(frame, viewer, match, now);
                break;
        }
        if (match != null) spectators(frame, match, now);
        return frame;
    }

    private void lobby(TabFrame.Builder frame, Player viewer, int online, int queued, int fighting) {
        int elo = KitType.getAllTypes().stream().anyMatch(KitType::isSupportsRanked)
                ? plugin.getEloHandler().getGlobalElo(viewer.getUniqueId()) : EloHandler.DEFAULT_ELO;
        frame.card(0, "Your Profile", Arrays.asList("&f" + viewer.getName(),
                TabText.stat("Your Elo", elo), TabText.stat("Ping", ping.applyAsInt(viewer) + "ms")));
        frame.card(1, "Server Status", Arrays.asList(TabText.online(online),
                TabText.stat("In Queue", queued), TabText.stat("In Fights", fighting)));
        MatchQueueEntry entry = queueEntry(viewer);
        Party party = plugin.getPartyHandler().getParty(viewer);
        Menu menu = Menu.getCurrentlyOpenedMenus().get(viewer.getName());
        Optional<UUID> following = plugin.getFollowHandler().getFollowing(viewer);
        String state = entry != null ? "Queued" : menu instanceof EditKitMenu ? "Kit Editor"
                : following.isPresent() ? "Following"
                : plugin.getLobbyHandler().isInSpectatorMode(viewer) ? "Spectator Mode" : "Lobby";
        List<String> status = new ArrayList<>();
        status.add(TabText.stat("State", state));
        status.add(TabText.stat("Party", party == null ? "Solo" : name(party.getLeader())));
        status.add(TabText.stat("Members", party == null ? 1 : party.getMembers().size()));
        if (entry != null) {
            status.add(TabText.stat(entry.getQueue().isRanked() ? "Ranked" : "Unranked",
                    TabText.plain(entry.getQueue().getKitType().getDisplayName())));
            status.add(TabText.stat("Waiting", duration(entry.getWaitSeconds())));
        } else if (menu instanceof EditKitMenu) {
            status.add(TabText.stat("Editing", TabText.plain(menu.getTitle(viewer)).replaceFirst("^Editing ", "")));
        } else if (following.isPresent()) {
            status.add(TabText.stat("Following", name(following.get())));
        }
        frame.card(2, "Your Status", status);
        if (plugin.getPlayerFreezeHandler().isFrozen(viewer)) frame.set(0, 6, "&fStatus: &b&lFrozen");
        if (staffMode(viewer)) frame.set(0, 7, "&fStatus: &b&lStaff Mode");
    }

    private void versus(TabFrame.Builder frame, Player viewer, Match match, long now) {
        MatchTeam original = match.getPreviousTeam(viewer.getUniqueId());
        MatchTeam left = original == null ? match.getTeams().get(0) : original;
        MatchTeam right = match.getTeams().get(0) == left ? match.getTeams().get(1) : match.getTeams().get(0);
        boolean team = TablistStats.scene(match, false) == TablistStats.Scene.TEAM;
        frame.card(0, sideName(match, left, team), sideStats(match, left, team, now));
        frame.card(2, sideName(match, right, team), sideStats(match, right, team, now));
        frame.card(1, "VS", Arrays.asList(TabText.stat("Kit", TabText.plain(match.getKitType().getDisplayName())),
                TabText.stat("State", phase(match)), TabText.stat("Duration", matchDuration(match, now))));
        frame.set(1, 2, "&f&lVS");
        String viewerState = participantState(match, viewer);
        if (plugin.getPlayerFreezeHandler().isFrozen(viewer)) viewerState = "Frozen";
        else if (staffMode(viewer)) viewerState = "Staff Mode";
        if (!"Playing".equals(viewerState)) frame.set(1, 6, TabText.stat("You", viewerState));
    }

    private void ffa(TabFrame.Builder frame, Player viewer, Match match, long now) {
        MatchTeam original = match.getPreviousTeam(viewer.getUniqueId());
        List<String> alive = new ArrayList<>();
        int total = 0;
        int teamsLeft = 0;
        for (MatchTeam team : match.getTeams()) {
            total += team.getAllMembers().size();
            if (!team.getAliveMembers().isEmpty()) teamsLeft++;
            for (UUID uuid : team.getAliveMembers()) alive.add(name(uuid));
        }
        alive.sort(String.CASE_INSENSITIVE_ORDER);
        if (original != null) {
            List<String> personal = metrics(match, Collections.singleton(viewer.getUniqueId()));
            personal.add(TabText.stat("CPS", cps(viewer.getUniqueId(), match, now)));
            personal.add(TabText.stat("State", participantState(match, viewer)));
            frame.card(0, viewer.getName(), personal);
        } else {
            List<String> preview = new ArrayList<>();
            int page = TabFrame.pageIndex(alive.size(), 3, now - startedAt, settings.pageMillis);
            int pages = Math.max(1, (alive.size() + 2) / 3);
            preview.add(TabText.stat("Page", (page + 1) + "/" + pages));
            for (int i = page * 3; i < Math.min(alive.size(), page * 3 + 3); i++) preview.add("&f" + alive.get(i));
            frame.card(0, "Alive Players", preview);
        }
        frame.card(1, "FFA", Arrays.asList(TabText.stat("Kit", TabText.plain(match.getKitType().getDisplayName())),
                TabText.stat("State", phase(match)), TabText.stat("Duration", matchDuration(match, now))));
        frame.card(2, "Match Status", Arrays.asList(TabText.stat("Players Left", alive.size() + "/" + total),
                TabText.stat("Teams Left", teamsLeft), TabText.stat("Ping", ping.applyAsInt(viewer) + "ms")));
        if (plugin.getPlayerFreezeHandler().isFrozen(viewer)) frame.set(1, 6, "&fYou: &bFrozen");
        else if (staffMode(viewer)) frame.set(1, 6, "&fYou: &bStaff Mode");
    }

    private void event(TabFrame.Builder frame, Player viewer, Game game) {
        frame.card(0, "Your Profile", Arrays.asList("&f" + viewer.getName(),
                TabText.stat("Ping", ping.applyAsInt(viewer) + "ms"),
                TabText.stat("Role", game.getSpectators().contains(viewer) ? "Spectating" : "Playing")));
        frame.card(1, game.getEvent().getName(), Arrays.asList(TabText.stat("State", game.getState().name()),
                TabText.stat("Host", game.getHost().getName())));
        int spectators = 0;
        int players = 0;
        for (Player member : game.getPlayers()) {
            if (!isPublic(member)) continue;
            if (game.getSpectators().contains(member)) spectators++;
            else players++;
        }
        frame.card(2, "Event Status", Arrays.asList(TabText.stat("Players", players),
                TabText.stat("Spectators", spectators)));
        if (plugin.getPlayerFreezeHandler().isFrozen(viewer)) frame.set(0, 6, "&fStatus: &bFrozen");
        if (staffMode(viewer)) frame.set(0, 7, "&fStatus: &bStaff Mode");
    }

    private List<String> sideStats(Match match, MatchTeam team, boolean multiple, long now) {
        List<String> lines = new ArrayList<>();
        if (multiple) {
            String left = team.getAliveMembers().size() + "/" + team.getAllMembers().size();
            long bots = team.getAllMembers().stream().filter(BotStoragePolicy::isBot).count();
            if (bots > 0) left += " (" + bots + " BOT)";
            lines.add(TabText.stat("Left", left));
        }
        lines.addAll(metrics(match, team.getAllMembers()));
        if (multiple) {
            int count = 0;
            int total = 0;
            for (UUID uuid : team.getAliveMembers()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && !BotStoragePolicy.isBot(uuid)) {
                    count++;
                    total += clickCount(uuid, match, now);
                }
            }
            lines.add(TabText.stat("Avg CPS", count == 0 ? "--" : String.format(Locale.ROOT, "%.1f", total / (double) count)));
        } else {
            lines.add(TabText.stat("CPS", cps(team.getFirstMember(), match, now)));
        }
        return lines;
    }

    private List<String> metrics(Match match, Collection<UUID> members) {
        List<String> lines = new ArrayList<>();
        if (match.getBedFightData() != null) {
            UUID first = members.iterator().next();
            MatchTeam team = match.getPreviousTeam(first);
            lines.add(TabText.stat("Bed", match.getBedFightData().isBedAlive(team) ? "Alive" : "Destroyed"));
            int kills = 0;
            for (UUID uuid : members) kills += match.getBedFightData().getKills(uuid);
            lines.add(TabText.stat("Kills", kills));
        } else if (BoxingRules.isBoxing(match)) {
            String value = Integer.toString((int) TablistStats.sum(match.getTotalHits(), members));
            if (members.size() == 1) value += "/" + BoxingRules.HIT_LIMIT;
            lines.add(TabText.stat("Hits", value));
        } else if (match.getKitType().getHealingMethod() == HealingMethod.SOUP) {
            lines.add(TabText.stat("Soups Left", healsLeft(match, members, HealingMethod.SOUP)));
        } else if (match.getKitType().getHealingMethod() == HealingMethod.GOLDEN_APPLE) {
            lines.add(TabText.stat("Gaps Left", healsLeft(match, members, HealingMethod.GOLDEN_APPLE)));
        } else if (usesHealthPotions(match)) {
            lines.add(TabText.stat("Potion Accuracy", TablistStats.accuracy(
                    TablistStats.sum(match.getThrownHp(), members), TablistStats.sum(match.getMissedHp(), members))));
        } else {
            lines.add(TabText.stat("Hits", (int) TablistStats.sum(match.getTotalHits(), members)));
        }
        return lines;
    }

    private boolean usesHealthPotions(Match match) {
        if (match.getTopFightData() != null || match.getKitType().getHealingMethod() != HealingMethod.POTIONS) return false;
        if (!match.getThrownHp().isEmpty()) return true;
        return hasHealthPotion(match.getKitType().getDefaultInventory()) || hasHealthPotion(match.getKitType().getEditorItems());
    }

    private boolean hasHealthPotion(ItemStack[] inventory) {
        for (ItemStack item : inventory) {
            if (item == null || item.getType() != Material.POTION || (item.getDurability() & 0x4000) == 0) continue;
            PotionType type = Potion.fromItemStack(item).getType();
            if (type == PotionType.INSTANT_HEAL || type == PotionType.REGEN) return true;
        }
        return false;
    }

    private int healsLeft(Match match, Collection<UUID> members, HealingMethod method) {
        int heals = 0;
        for (UUID uuid : members) {
            if (members.size() > 1 && !ended(match) && match.getTeam(uuid) == null) continue;
            PostMatchPlayer snapshot = match.getPostMatchPlayers().get(uuid);
            if (snapshot != null && (match.getTeam(uuid) == null || ended(match))) {
                heals += method.count(snapshot.getInventory());
            } else {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null) heals += method.count(player.getInventory().getContents());
            }
        }
        return heals;
    }

    private String sideName(Match match, MatchTeam team, boolean multiple) {
        if (!multiple) {
            UUID uuid = team.getFirstMember();
            return (BotStoragePolicy.isBot(uuid) ? "BOT " : "") + name(uuid);
        }
        if (match.getContext().getKind() == MatchKind.PARTY_TEAM_SPLIT
                || match.getContext().getKind() == MatchKind.PARTY_TEAM_SPLIT_WITH_BOT) {
            return "Team " + (match.getTeams().indexOf(team) + 1);
        }
        if (team.getAllMembers().stream().allMatch(BotStoragePolicy::isBot)) return "Bot Team";
        for (UUID uuid : team.getAllMembers()) {
            Player player = Bukkit.getPlayer(uuid);
            Party party = player == null ? null : plugin.getPartyHandler().getParty(player);
            if (party != null && team.getAllMembers().contains(party.getLeader())) return name(party.getLeader()) + "'s Party";
        }
        return "Team " + (match.getTeams().indexOf(team) + 1);
    }

    private void spectators(TabFrame.Builder frame, Match match, long now) {
        List<String> names = new ArrayList<>();
        for (UUID uuid : match.getSpectators()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && isPublic(player) && !staffMode(player)) names.add(player.getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        frame.set(0, 7, "&fSpectators:");
        int page = TabFrame.pageIndex(names.size(), 2, now - startedAt, settings.pageMillis);
        for (int i = 0; i < 2 && page * 2 + i < names.size(); i++) frame.set(i + 1, 7, "&f" + names.get(page * 2 + i));
    }

    private MatchQueueEntry queueEntry(Player player) {
        MatchQueueEntry solo = plugin.getQueueHandler().getQueueEntry(player.getUniqueId());
        if (solo != null) return solo;
        Party party = plugin.getPartyHandler().getParty(player);
        return party == null ? null : plugin.getQueueHandler().getQueueEntry(party);
    }

    private String name(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) return player.getName();
        String cached = plugin.getUuidCache().name(uuid);
        return cached == null ? "Unknown" : TabText.plain(cached);
    }

    static boolean isPublic(Player player) {
        if (BotStoragePolicy.isBot(player.getUniqueId()) || player.hasMetadata("invisible")
                || player.hasMetadata("vanished")) return false;
        PlayerData profile = profile(player);
        return profile == null || !profile.isVanished();
    }

    private static boolean staffMode(Player player) {
        if (player.hasMetadata("ModMode")) return true;
        PlayerData profile = profile(player);
        return profile != null && profile.isInStaffMode();
    }

    private static PlayerData profile(Player player) {
        try {
            return AquaCoreAPI.isRegistered() ? AquaCoreAPI.INSTANCE.getPlayerData(player.getUniqueId()) : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private String cps(UUID uuid, Match match, long now) {
        return BotStoragePolicy.isBot(uuid) ? "--" : Integer.toString(clickCount(uuid, match, now));
    }

    private int clickCount(UUID uuid, Match match, long now) {
        if (!ended(match)) return clicks.count(uuid, now);
        return finishedClicks.computeIfAbsent(match, ignored -> {
            Map<UUID, Integer> finalClicks = new HashMap<>();
            for (MatchTeam team : match.getTeams()) {
                for (UUID member : team.getAllMembers()) finalClicks.put(member, clicks.count(member, now));
            }
            return finalClicks;
        }).getOrDefault(uuid, 0);
    }

    private static boolean ended(Match match) {
        return match.getState() == MatchState.ENDING || match.getState() == MatchState.TERMINATED;
    }

    private String participantState(Match match, Player viewer) {
        if (match.getPreviousTeam(viewer.getUniqueId()) == null) return "Spectating";
        if (match.getBedFightData() != null && match.getBedFightData().isRespawning(viewer)) return "Respawning";
        return match.getTeam(viewer.getUniqueId()) == null ? "Eliminated" : "Playing";
    }

    private static String phase(Match match) {
        if (match.getState() == MatchState.COUNTDOWN) return "Starting";
        return ended(match) ? "Ended" : "In Progress";
    }

    private static String matchDuration(Match match, long now) {
        if (match.getStartedAt() == null) return "00:00";
        long end = match.getEndedAt() == null ? now : match.getEndedAt().getTime();
        return duration(Math.max(0, end - match.getStartedAt().getTime()) / 1000L);
    }

    private static String duration(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        if (running && event.getAnimationType() == PlayerAnimationType.ARM_SWING
                && !BotStoragePolicy.isBot(event.getPlayer().getUniqueId())) {
            clicks.record(event.getPlayer().getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, this::refresh);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        clicks.remove(event.getPlayer().getUniqueId());
        pendingHeaderClear.remove(event.getPlayer().getUniqueId());
        Map<UUID, TabFrame> updated = new HashMap<>(frames);
        updated.remove(event.getPlayer().getUniqueId());
        frames = Collections.unmodifiableMap(updated);
    }

    public void shutdown() {
        if (!running) return;
        running = false;
        if (refreshTask != null) refreshTask.cancel();
        clicks.clear();
        finishedClicks.clear();
        frames = Collections.emptyMap();
        // Leave the disabled provider installed: qLib needs provide() == null
        // to remove its fake entries. Clearing the provider skips that reset.
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (TabUtils.is18(player)) {
                pendingHeaderClear.add(player.getUniqueId());
                clearHeader(player);
            }
        }
    }

    private static void clearHeader(Player player) {
        ((CraftPlayer) player).getHandle().playerConnection.sendPacket(
                new ProtocolInjector.PacketTabHeader(ChatSerializer.a("{\"text\":\"\"}"),
                        ChatSerializer.a("{\"text\":\"\"}")));
    }
}
