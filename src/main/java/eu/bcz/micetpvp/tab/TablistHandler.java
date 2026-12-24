package eu.bcz.micetpvp.tab;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.event.mode.TournamentMode;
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
import me.activated.core.api.rank.RankData;
import me.activated.core.plugin.AquaCoreAPI;
import net.frozenorb.qlib.tab.FrozenTabHandler;
import net.frozenorb.qlib.tab.TabUtils;
import net.frozenorb.qlib.util.PlayerUtils;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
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
import org.spigotmc.SpigotConfig;

import java.util.*;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Captures Bukkit state and sends complete tab frames on the main thread.
 */
public final class TablistHandler implements Listener {
    static final class TabRank {
        static final TabRank DEFAULT = new TabRank(true, Integer.MIN_VALUE, ChatColor.WHITE.toString());

        final boolean defaultRank;
        final int weight;
        final String color;

        TabRank(boolean defaultRank, int weight, String color) {
            this.defaultRank = defaultRank;
            this.weight = weight;
            this.color = color == null || color.isEmpty() ? ChatColor.WHITE.toString() : color;
        }
    }

    private final MicetPvP plugin;
    private final TablistSettings settings;
    private final ToIntFunction<Player> ping;
    private final Function<Player, TabRank> rankResolver;
    private final ClickTracker clicks = new ClickTracker();
    private final Map<Match, Map<UUID, Integer>> finishedClicks = new IdentityHashMap<>();
    private volatile Map<UUID, TabFrame> frames = Collections.emptyMap();
    private volatile boolean running;
    private BukkitTask refreshTask;
    private TablistPackets packets;
    private long startedAt;

    public TablistHandler(MicetPvP plugin) {
        this(plugin, new TablistSettings(plugin.getConfig()), PlayerUtils::getPing, TablistHandler::aquaRank);
    }

    TablistHandler(MicetPvP plugin, TablistSettings settings, ToIntFunction<Player> ping) {
        this(plugin, settings, ping, TablistHandler::aquaRank);
    }

    TablistHandler(MicetPvP plugin, TablistSettings settings, ToIntFunction<Player> ping,
                   Function<Player, TabRank> rankResolver) {
        this.plugin = plugin;
        this.settings = settings;
        this.ping = ping;
        this.rankResolver = rankResolver;
    }

    public void enable() {
        if (!settings.enabled) return;
        if (SpigotConfig.onlyCustomTab || !SpigotConfig.playerListPackets) {
            plugin.getLogger().severe("Custom tablist disabled: native player profiles must remain enabled. "
                    + "Set spigot.yml settings.only-custom-tab: false and settings.disable.player-list-packets: false, "
                    + "then fully restart the server.");
            return;
        }
        // qLib's thread and its legacy TabAdapter must not own the same list.
        FrozenTabHandler.setLayoutProvider(null);
        packets = new TablistPackets(plugin);
        running = true;
        startedAt = System.currentTimeMillis();
        refresh();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, settings.refreshTicks, settings.refreshTicks);
    }

    public void refreshNow() {
        if (!running) return;
        if (Bukkit.isPrimaryThread()) {
            refresh();
        } else {
            Bukkit.getScheduler().runTask(plugin, this::refresh);
        }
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
        Map<UUID, TabRank> ranks = new HashMap<>(humans.size());
        Map<UUID, String> queueSuffixes = new HashMap<>(humans.size());
        for (Player player : humans) {
            TabRank resolved = rankResolver.apply(player);
            ranks.put(player.getUniqueId(), resolved == null ? TabRank.DEFAULT : resolved);
            queueSuffixes.put(player.getUniqueId(), plugin.getQueueHandler().getQueueSuffix(player));
        }
        publicPlayers.sort(Comparator
                .<Player>comparingInt(player -> ranks.get(player.getUniqueId()).defaultRank ? 1 : 0)
                .thenComparing(Comparator.comparingInt((Player player) -> ranks.get(player.getUniqueId()).weight).reversed())
                .thenComparing(Player::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Player::getUniqueId));
        Map<UUID, TabFrame> updated = new HashMap<>();
        Set<Match> attached = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Player viewer : humans) {
            if (TabUtils.is18(viewer)) {
                // Keep the existing brand/contact header and footer, plus rank colors on native rows.
                TabFrame.Builder modern = new TabFrame.Builder(true, settings);
                for (Player target : humans) {
                    if (!canSeeInPlayerList(viewer, target)) continue;
                    GameProfile targetProfile = playerProfile(target);
                    String queueSuffix = queueSuffixes.getOrDefault(target.getUniqueId(), "");
                    String displayName = ranks.get(target.getUniqueId()).color
                            + TabText.plain(targetProfile.getName())
                            + (queueSuffix.isEmpty() ? "" : " " + queueSuffix);
                    modern.modernDisplay(targetProfile, displayName);
                }
                updated.put(viewer.getUniqueId(), modern.build());
                continue;
            }
            Match match = plugin.getMatchHandler().getMatchPlayingOrSpectating(viewer);
            if (match != null) attached.add(match);
            TabFrame.Builder frame = capture(viewer, match, false,
                    publicPlayers.size(), queued, fighting, now);
            List<TabFrame.Entry> lobby = new ArrayList<>(), matches = new ArrayList<>();
            for (Player player : publicPlayers) {
                String color = ranks.get(player.getUniqueId()).color;
                (inMatchGroup(player) ? matches : lobby).add(new TabFrame.Entry(player.getName(), ping.applyAsInt(player), color,
                        queueSuffixes.getOrDefault(player.getUniqueId(), "")));
            }
            updated.put(viewer.getUniqueId(), frame.rosters(lobby, matches, now - startedAt).build());
        }
        finishedClicks.keySet().retainAll(attached);
        frames = Collections.unmodifiableMap(updated);
        if (packets != null) {
            for (Player viewer : humans) packets.update(viewer, updated.get(viewer.getUniqueId()));
        }
    }

    private boolean inMatchGroup(Player player) {
        if (plugin.getMatchHandler().getMatchPlayingOrSpectating(player) != null) return true;
        EventManager events = plugin.getEventManager();
        return events != null && events.isInEventArena(player);
    }

    TabFrame.Builder capture(Player viewer, Match match, boolean modern, int online,
                             int queued, int fighting, long now) {
        TabFrame.Builder frame = new TabFrame.Builder(modern, settings);
        EventManager events = plugin.getEventManager();
        EventSession session = match == null && events != null ? events.getSession(viewer) : null;
        boolean activeEvent = session != null && session.isOccupyingArena();
        switch (TablistStats.scene(match, activeEvent)) {
            case LOBBY:
                lobby(frame, viewer, online, queued, fighting);
                break;
            case EVENT:
                event(frame, viewer, session);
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
        frame.card(0, "Your Profile", Arrays.asList(
                TabText.stat("Your Elo", elo), TabText.stat("Ping", ping.applyAsInt(viewer) + "ms")));
        frame.card(1, "Server Status", Arrays.asList(TabText.online(online),
                TabText.stat("In Queue", queued), TabText.stat("In Fights", fighting)));
        MatchQueueEntry entry = queueEntry(viewer);
        Party party = plugin.getPartyHandler().getParty(viewer);
        Menu menu = Menu.getCurrentlyOpenedMenus().get(viewer.getName());
        Optional<UUID> following = plugin.getFollowHandler().getFollowing(viewer);
        EventManager events = plugin.getEventManager();
        EventSession session = events == null ? null : events.getSession(viewer);
        TournamentMode tournamentMode = session != null
                && session.getType() == EventType.TOURNAMENT
                && session.getMode() instanceof TournamentMode
                ? (TournamentMode) session.getMode() : null;
        String state = tournamentMode != null ? "Tournament"
                : entry != null ? "Queued" : menu instanceof EditKitMenu ? "Kit Editor"
                : following.isPresent() ? "Following"
                : plugin.getLobbyHandler().isInSpectatorMode(viewer) ? "Spectator Mode" : "Lobby";
        List<String> status = new ArrayList<>();
        status.add(TabText.stat("State", state));
        if (tournamentMode != null) {
            if (tournamentMode.getStage() == TournamentMode.Stage.WAITING_FOR_TEAMS) {
                status.add(TabText.stat("Teams", tournamentMode.getActiveTeamCount()
                        + "/" + session.getOptions().getRequiredTeams()));
            } else if (tournamentMode.getStage() == TournamentMode.Stage.COUNTDOWN) {
                status.add(TabText.stat("Start", Math.max(0, tournamentMode.getCountdownSeconds()) + "s"));
            } else if (tournamentMode.getCurrentRound() > 0) {
                status.add(TabText.stat("Round", "#" + tournamentMode.getCurrentRound()));
                status.add(TabText.stat("Left", tournamentMode.getActiveTeamCount()));
            }
        }
        if (party != null && status.size() < 5) {
            status.add(TabText.stat("Party", name(party.getLeader())));
            if (status.size() < 5) status.add(TabText.stat("Members", party.getMembers().size()));
        }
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
        String leftName = sideName(match, left, team), rightName = sideName(match, right, team);
        frame.card(0, leftName, sideStats(match, left, team, now)).set(0, 2, (original == null ? "&d" : "&a") + TabText.plain(leftName));
        frame.card(2, rightName, sideStats(match, right, team, now)).set(2, 2, (original == null ? "&b" : "&c") + TabText.plain(rightName));
        frame.set(1, 2, "&f&lVS");
        frame.set(1, 3, TabText.stat("State", phase(match)));
        frame.set(1, 4, TabText.stat("Duration", matchDuration(match, now)));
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
            frame.set(0, 2, "&a" + viewer.getName());
        } else {
            List<String> preview = new ArrayList<>();
            int page = TabFrame.pageIndex(alive.size(), 3, now - startedAt, settings.pageMillis);
            int pages = Math.max(1, (alive.size() + 2) / 3);
            preview.add(TabText.stat("Page", (page + 1) + "/" + pages));
            for (int i = page * 3; i < Math.min(alive.size(), page * 3 + 3); i++) preview.add("&a" + alive.get(i));
            frame.card(0, "Alive Players", preview);
        }
        frame.card(1, "FFA", Arrays.asList(TabText.stat("Kit", TabText.plain(match.getKitType().getDisplayName())),
                TabText.stat("State", phase(match)), TabText.stat("Duration", matchDuration(match, now))));
        frame.card(2, "Match Status", Arrays.asList(TabText.stat("Players Left", alive.size() + "/" + total),
                TabText.stat("Teams Left", teamsLeft), TabText.stat("Ping", ping.applyAsInt(viewer) + "ms")));
        if (plugin.getPlayerFreezeHandler().isFrozen(viewer)) frame.set(1, 6, "&fYou: &bFrozen");
        else if (staffMode(viewer)) frame.set(1, 6, "&fYou: &bStaff Mode");
    }

    private void event(TabFrame.Builder frame, Player viewer, EventSession session) {
        frame.card(0, "Your Profile", Arrays.asList(TabText.stat("Ping", ping.applyAsInt(viewer) + "ms"),
                TabText.stat("Role", session.isSpectator(viewer.getUniqueId()) ? "Spectating" : "Playing")));
        frame.card(1, session.getType().getId(), Arrays.asList(TabText.stat("State", session.getState().name()),
                TabText.stat("Host", session.getHostName())));
        int spectators = 0;
        int players = 0;
        for (Player member : session.getOnlineParticipants()) {
            if (isPublic(member)) players++;
        }
        for (Player member : session.getOnlineSpectators()) {
            if (isPublic(member)) spectators++;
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
        } else if (match.getFireballFightData() != null) {
            UUID first = members.iterator().next();
            MatchTeam team = match.getPreviousTeam(first);
            lines.add(TabText.stat("Bed", match.getFireballFightData().isBedAlive(team) ? "Alive" : "Destroyed"));
            int kills = 0;
            for (UUID uuid : members) kills += match.getFireballFightData().getKills(uuid);
            lines.add(TabText.stat("Kills", kills));
        } else if (match.getEmeraldRushData() != null) {
            UUID first = members.iterator().next();
            MatchTeam team = match.getPreviousTeam(first);
            int lives = match.getEmeraldRushData().getLives(team);
            lines.add(TabText.stat("Lives", lives > 0 ? Integer.toString(lives) : "Final"));
            int kills = 0;
            for (UUID uuid : members) kills += match.getEmeraldRushData().getKills(uuid);
            lines.add(TabText.stat("Kills", kills));
        } else if (match.getBlockFightData() != null) {
            UUID first = members.iterator().next();
            MatchTeam team = match.getPreviousTeam(first);
            lines.add(TabText.stat("Hits", match.getBlockFightData().getTeamHits(team)
                    + "/" + match.getBlockFightData().getHitLimit()));
        } else if (BoxingRules.isBoxing(match)) {
            String value = Integer.toString((int) TablistStats.sum(match.getTotalHits(), members));
            if (members.size() == 1) value += "/" + BoxingRules.HIT_LIMIT;
            lines.add(TabText.stat("Hits", value));
        } else if (match.getKitType().getHealingMethod() == HealingMethod.SOUP) {
            lines.add(TabText.stat("Soups Left", healsLeft(match, members, HealingMethod.SOUP)));
        } else if (match.getKitType().getHealingMethod() == HealingMethod.GOLDEN_APPLE) {
            lines.add(TabText.stat("Gaps Left", healsLeft(match, members, HealingMethod.GOLDEN_APPLE)));
        } else if (usesHealthPotions(match)) {
            lines.add(TabText.stat("POT ACC", TablistStats.accuracy(
                    TablistStats.sum(match.getThrownHp(), members), TablistStats.sum(match.getMissedHp(), members))));
        } else {
            lines.add(TabText.stat("Hits", (int) TablistStats.sum(match.getTotalHits(), members)));
        }
        return lines;
    }

    private boolean usesHealthPotions(Match match) {
        if (match.getTopFightData() != null
                || match.getFireballFightData() != null
                || match.getBlockFightData() != null
                || match.getEmeraldRushData() != null
                || match.getSkyWarsData() != null
                || match.getKitType().getHealingMethod() != HealingMethod.POTIONS) return false;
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
        if (names.isEmpty()) return;
        frame.set(0, 7, "&fSpectators:");
        int page = TabFrame.pageIndex(names.size(), 1, now - startedAt, settings.pageMillis);
        frame.set(2, 7, "&7" + names.get(page));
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

    static TabRank resolveRank(RankData rank) {
        return resolveRank(rank, null);
    }

    static TabRank resolveRank(RankData rank, String customNameColor) {
        TabRank base;
        if (rank == null || rank.isDefaultRank()) {
            base = TabRank.DEFAULT;
        } else {
            String style;
            if (rank.getColor() != null) {
                style = rank.getDisplayColor();
            } else {
                StringBuilder fallback = new StringBuilder(ChatColor.WHITE.toString());
                if (rank.isBold()) fallback.append(ChatColor.BOLD);
                if (rank.isItalic()) fallback.append(ChatColor.ITALIC);
                style = fallback.toString();
            }
            base = new TabRank(false, rank.getWeight(), style);
        }
        if (customNameColor != null && !customNameColor.isEmpty()) {
            return new TabRank(base.defaultRank, base.weight, customNameColor);
        }
        return base;
    }

    private static TabRank aquaRank(Player player) {
        PlayerData data = profile(player);
        if (data == null) return TabRank.DEFAULT;
        try {
            RankData highestRank = data.getHighestRank();
            String customColor = null;
            try {
                customColor = data.getCustomNameColor(player);
            } catch (RuntimeException | LinkageError unavailable) {
                // Older AquaCore build without getCustomNameColor; fall back to rank color only.
            }
            return resolveRank(highestRank, customColor);
        } catch (RuntimeException | LinkageError unavailable) {
            return TabRank.DEFAULT;
        }
    }

    private static boolean canSeeInPlayerList(Player viewer, Player target) {
        if (viewer == target || viewer.getUniqueId().equals(target.getUniqueId())) return true;
        if (!(viewer instanceof CraftPlayer)) return true;
        try {
            return ((CraftPlayer) viewer).canSeeInPlayerList(target);
        } catch (NullPointerException uninitializedTestStub) {
            return true;
        }
    }

    private static GameProfile playerProfile(Player player) {
        if (player instanceof CraftPlayer) {
            EntityPlayer handle = ((CraftPlayer) player).getHandle();
            if (handle != null) {
                try {
                    GameProfile profile = handle.getDisguiseProfile();
                    if (profile != null) return profile;
                } catch (NullPointerException ignored) {
                    // Fall back when unit test stubs do not populate CraftPlayer disguise fields.
                }
                GameProfile profile = handle.getProfile();
                if (profile != null) return profile;
            }
        }
        return new GameProfile(player.getUniqueId(), player.getName());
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
        if (match.getState() == MatchState.COUNTDOWN || match.getStartedAt() == null) return "00:00";
        long end = match.getEndedAt() == null ? now : match.getEndedAt().getTime();
        return duration(Math.max(0, end - match.getStartedAt().getTime()) / 1000L);
    }

    private static String duration(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        if (running && event.getAnimationType() == PlayerAnimationType.ARM_SWING
                && !BotStoragePolicy.isBot(event.getPlayer().getUniqueId())
                && !SwingTarget.isBlock(event.getPlayer())) {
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
        if (packets != null) packets.forget(event.getPlayer());
        Map<UUID, TabFrame> updated = new HashMap<>(frames);
        updated.remove(event.getPlayer().getUniqueId());
        frames = Collections.unmodifiableMap(updated);
        Bukkit.getScheduler().runTask(plugin, this::refresh);
    }

    public void shutdown() {
        if (!running) return;
        running = false;
        if (refreshTask != null) refreshTask.cancel();
        clicks.clear();
        finishedClicks.clear();
        frames = Collections.emptyMap();
        if (packets != null) packets.close();
    }
}
