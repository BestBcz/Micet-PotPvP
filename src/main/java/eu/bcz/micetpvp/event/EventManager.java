package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.event.mode.BracketsMode;
import eu.bcz.micetpvp.event.mode.LmsMode;
import eu.bcz.micetpvp.event.mode.SkywarsMode;
import eu.bcz.micetpvp.event.mode.SumoMode;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.npc.TournamentNpcManager;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Unified orchestrator for both Public and Party-private Events & Tournaments.
 * Replaces legacy Morpheus GameQueue, EventTask, and TournamentHandler.
 */
public final class EventManager {

    public interface ArenaProvider {
        Optional<Arena> allocate(EventType type);
        void release(Arena arena);
    }

    private final MicetPvP plugin;
    private final EventConfig config;
    private final LongSupplier clock;
    private final Function<EventType, EventMode> modeFactory;
    private ArenaProvider arenaProvider;

    private final AtomicInteger nextSessionId = new AtomicInteger(1);
    private final Deque<EventSession> publicQueue = new ArrayDeque<>();
    private final List<EventSession> activePublicSessions = new ArrayList<>();
    private final Map<UUID, EventSession> activePartySessions = new HashMap<>();
    private final Map<UUID, EventSession> playerSessionIndex = new HashMap<>();
    private final Map<UUID, Long> publicHostCooldowns = new HashMap<>();

    private TournamentNpcManager npcManager;
    private BukkitTask tickTask;

    public EventManager(MicetPvP plugin) {
        this(plugin, new EventConfig(plugin), System::currentTimeMillis, EventManager::defaultModeFactory);
    }

    public EventManager(MicetPvP plugin, EventConfig config, LongSupplier clock,
                        Function<EventType, EventMode> modeFactory) {
        this.plugin = plugin;
        this.config = config;
        this.clock = clock == null ? System::currentTimeMillis : clock;
        this.modeFactory = modeFactory == null ? EventManager::defaultModeFactory : modeFactory;
    }

    private static EventMode defaultModeFactory(EventType type) {
        switch (type) {
            case SUMO:
                return new SumoMode();
            case BRACKETS:
                return new BracketsMode();
            case LMS:
                return new LmsMode();
            case SKYWARS:
                return new SkywarsMode();
            case TOURNAMENT:
                return new TournamentMode();
            default:
                throw new IllegalArgumentException("Unsupported EventType: " + type);
        }
    }

    public void enable() {
        if (plugin == null) {
            return;
        }
        Bukkit.getPluginManager().registerEvents(new EventProtectionListener(this), plugin);
        Bukkit.getPluginManager().registerEvents(new EventModeDispatcherListener(this), plugin);
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);

        npcManager = new TournamentNpcManager(plugin, this);
        npcManager.enable();
    }

    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (npcManager != null) {
            npcManager.shutdown();
            npcManager = null;
        }
        publicQueue.clear();
        for (EventSession session : new ArrayList<>(activePublicSessions)) {
            session.end();
        }
        for (EventSession session : new ArrayList<>(activePartySessions.values())) {
            session.end();
        }
        activePublicSessions.clear();
        activePartySessions.clear();
        playerSessionIndex.clear();
    }

    public void reloadConfig() {
        config.reload();
        if (npcManager != null) {
            npcManager.reload();
        }
    }

    public MicetPvP getPlugin() {
        return plugin;
    }

    public EventConfig getConfig() {
        return config;
    }

    public void setArenaProvider(ArenaProvider arenaProvider) {
        this.arenaProvider = arenaProvider;
    }

    public TournamentNpcManager getNpcManager() {
        return npcManager;
    }

    void logWarning(String message) {
        if (plugin != null && plugin.getLogger() != null) {
            plugin.getLogger().warning(message);
        }
    }

    void indexPlayer(UUID uuid, EventSession session) {
        if (uuid != null && session != null) {
            playerSessionIndex.put(uuid, session);
        }
    }

    void unindexPlayer(UUID uuid, EventSession session) {
        if (uuid != null) {
            playerSessionIndex.remove(uuid, session);
        }
    }

    void onSessionEnded(EventSession session) {
        activePublicSessions.remove(session);
        publicQueue.remove(session);
        if (session.getPartyId() != null) {
            activePartySessions.remove(session.getPartyId(), session);
        }
        refreshNpcHologramIfRelevant(session);
    }

    public void refreshNpcHologramIfRelevant(EventSession session) {
        if (npcManager != null && session != null
                && session.getScope() == EventScope.PUBLIC
                && session.getType() == EventType.TOURNAMENT) {
            npcManager.refreshHologram();
        }
    }

    // -------------------------------------------------------------------------
    // Public Hosting
    // -------------------------------------------------------------------------

    public EventSession hostPublic(Player host, EventType type, EventOptions options) {
        if (host == null || type == null || options == null) {
            return null;
        }
        if (!type.canHostPublic(host)) {
            MenuText.send(host, "event.host-no-permission");
            return null;
        }
        long remainingCooldown = getRemainingCooldownMillis(host);
        if (remainingCooldown > 0L) {
            MenuText.send(host, "event.host-cooldown-active", formatCooldown(remainingCooldown));
            return null;
        }
        if (type == EventType.TOURNAMENT) {
            return createPublicTournament(host, host.getUniqueId(), host.getName(), options);
        }

        for (EventSession queued : publicQueue) {
            if (host.getUniqueId().equals(queued.getHostUuid())) {
                MenuText.send(host, "event.already-queued-host");
                return null;
            }
        }
        if (publicQueue.size() >= config.getPublicMaxQueueSize()) {
            MenuText.send(host, "event.public-queue-full");
            return null;
        }
        if (!validateModeKit(host, type, options)) {
            return null;
        }

        EventSession session = new EventSession(
                nextSessionId.getAndIncrement(),
                this,
                type,
                EventScope.PUBLIC,
                host.getUniqueId(),
                host.getName(),
                null,
                options,
                modeFactory.apply(type));

        recordCooldown(host);
        publicQueue.addLast(session);
        MenuText.send(host, "event.public-queued", EventMenuText.name(host, type), session.getId());
        tryStartNextQueuedPublicEvent();
        return session;
    }

    public EventSession hostPublicTournamentFromConsole(CommandSender sender, EventOptions options) {
        UUID hostUuid = sender instanceof Player ? ((Player) sender).getUniqueId() : null;
        String hostName = sender instanceof Player ? sender.getName() : "Console";
        if (sender instanceof Player) {
            Player player = (Player) sender;
            if (!EventType.TOURNAMENT.canHostPublic(player)) {
                MenuText.send(player, "event.host-no-permission");
                return null;
            }
            long cooldown = getRemainingCooldownMillis(player);
            if (cooldown > 0L) {
                MenuText.send(player, "event.host-cooldown-active", formatCooldown(cooldown));
                return null;
            }
        }
        return createPublicTournament(sender, hostUuid, hostName, options);
    }

    private EventSession createPublicTournament(CommandSender sender, UUID hostUuid, String hostName,
                                                EventOptions options) {
        if (getActivePublicTournament() != null) {
            MenuText.send(sender, "event.tournament-already-running");
            return null;
        }
        KitType kit = options.resolveKitType();
        if (kit == null) {
            MenuText.send(sender, "event.kit-not-found", String.valueOf(options.getKitId()));
            return null;
        }
        if (options.getTeamSize() < 1 || options.getTeamSize() > 10) {
            MenuText.send(sender, "event.invalid-team-size");
            return null;
        }
        if (options.getRequiredTeams() < 2) {
            MenuText.send(sender, "event.invalid-required-teams");
            return null;
        }
        if (!NoMisplaceKb.validate(kit, options.getKbSelection(), sender)) {
            return null;
        }

        EventSession session = new EventSession(
                nextSessionId.getAndIncrement(),
                this,
                EventType.TOURNAMENT,
                EventScope.PUBLIC,
                hostUuid,
                hostName,
                null,
                options,
                modeFactory.apply(EventType.TOURNAMENT));

        if (sender instanceof Player) {
            recordCooldown((Player) sender);
        }
        activePublicSessions.add(session);
        session.setState(EventState.RECRUITING);
        session.getMode().onRecruitingStart(session);
        if (npcManager != null) {
            npcManager.refreshHologram();
        }
        return session;
    }

    // -------------------------------------------------------------------------
    // Party-Private Hosting (Free for all party leaders, concurrent, immediate)
    // -------------------------------------------------------------------------

    public EventSession hostParty(Player leader, EventType type, EventOptions options) {
        if (leader == null || type == null || options == null) {
            return null;
        }
        Party party = plugin == null || plugin.getPartyHandler() == null
                ? null
                : plugin.getPartyHandler().getParty(leader);
        if (party == null || !party.isLeader(leader.getUniqueId())) {
            MenuText.send(leader, "event.party-only-leader");
            return null;
        }
        if (activePartySessions.containsKey(party.getPartyId())) {
            MenuText.send(leader, "event.party-event-already-running");
            return null;
        }
        if (!MicetPvPValidation.canStartPartyEvent(party, leader)) {
            return null;
        }
        if (!validateModeKit(leader, type, options)) {
            return null;
        }

        EventMode mode = modeFactory.apply(type);
        int minPlayers = mode.getMinPlayers(options);
        List<Player> onlineMembers = new ArrayList<>();
        for (UUID memberId : party.getMembers()) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null && member.isOnline()) {
                onlineMembers.add(member);
            }
        }
        if (onlineMembers.size() < minPlayers) {
            MenuText.send(leader, "event.party-not-enough-members", minPlayers);
            return null;
        }

        Arena allocated = null;
        if (type.usesDedicatedArena()) {
            Optional<Arena> arenaOpt = allocateEventArena(type);
            if (!arenaOpt.isPresent()) {
                MenuText.send(leader, "event.no-arena-available", EventMenuText.name(leader, type));
                return null;
            }
            allocated = arenaOpt.get();
            if ((type == EventType.LMS || type == EventType.SKYWARS)
                    && (allocated.getEventSpawns() == null || allocated.getEventSpawns().isEmpty())) {
                releaseArenaQuietly(allocated);
                MenuText.send(leader, "event.no-arena-available", EventMenuText.name(leader, type));
                return null;
            }
        }

        EventSession session = new EventSession(
                nextSessionId.getAndIncrement(),
                this,
                type,
                EventScope.PARTY,
                leader.getUniqueId(),
                leader.getName(),
                party.getPartyId(),
                options,
                mode);
        if (allocated != null) {
            session.setArena(allocated);
        }

        activePartySessions.put(party.getPartyId(), session);
        session.setState(EventState.RECRUITING);

        for (Player member : onlineMembers) {
            session.registerParticipantInternal(member.getUniqueId());
            if (type.usesDedicatedArena()) {
                session.resetToEventLobby(member);
            }
            MenuText.send(member, "event.party-started", EventMenuText.name(member, type));
        }
        session.refreshAllVisuals();

        if (options.isDuos() && config.getPartyDuoPairingSeconds() > 0) {
            beginPartyDuoPairing(session);
        } else {
            session.startGameplay();
        }
        return session;
    }

    private void beginPartyDuoPairing(EventSession session) {
        int seconds = config.getPartyDuoPairingSeconds();
        session.setState(EventState.PAIRING);
        session.sendLocalized("event.pairing-started", seconds);
        if (plugin != null) {
            EventCountdown.start(plugin, session, seconds, null, () -> {
                if (session.getState() == EventState.PAIRING) {
                    session.startGameplay();
                }
            });
        } else {
            session.startGameplay();
        }
    }

    private boolean validateModeKit(CommandSender sender, EventType type, EventOptions options) {
        if (type == EventType.BRACKETS || type == EventType.LMS || type == EventType.TOURNAMENT) {
            KitType kit = options.resolveKitType();
            if (kit == null) {
                MenuText.send(sender, "event.kit-not-found", String.valueOf(options.getKitId()));
                return false;
            }
            if (type == EventType.TOURNAMENT && !NoMisplaceKb.validate(kit, options.getKbSelection(), sender)) {
                return false;
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Join / Spectate / Leave / Admin Actions
    // -------------------------------------------------------------------------

    public boolean joinPublic(Player player, EventSession session) {
        if (player == null || session == null) {
            return false;
        }
        if (session.getScope() != EventScope.PUBLIC || session.getState() == EventState.ENDED) {
            MenuText.send(player, "event.cannot-join-state");
            return false;
        }
        if (getSession(player) != null) {
            MenuText.send(player, "event.already-in-event");
            return false;
        }
        if (session.getType() == EventType.TOURNAMENT) {
            TournamentMode mode = (TournamentMode) session.getMode();
            return mode.tryJoinPublic(session, player);
        }
        if (session.getState() != EventState.RECRUITING) {
            MenuText.send(player, "event.cannot-join-state");
            return false;
        }
        if (!MicetPvPValidation.canJoinPublicEvent(player)) {
            return false;
        }
        int max = session.getMaxPlayers();
        if (max > 0 && session.getParticipants().size() >= max) {
            MenuText.send(player, "event.event-full");
            return false;
        }
        session.addParticipant(player);
        if (max > 0 && session.getParticipants().size() >= max) {
            session.startGameplay();
        }
        return true;
    }

    public boolean spectatePublic(Player player, EventSession session) {
        if (player == null || session == null || session.getScope() != EventScope.PUBLIC
                || session.getState() == EventState.ENDED) {
            return false;
        }
        if (getSession(player) != null) {
            MenuText.send(player, "event.already-in-event");
            return false;
        }
        if (session.getType() == EventType.TOURNAMENT) {
            TournamentMode mode = (TournamentMode) session.getMode();
            return mode.spectateRandomMatch(session, player);
        }
        if (!MicetPvPValidation.canJoinPublicEvent(player)) {
            return false;
        }
        session.addSpectator(player, true);
        return true;
    }

    public boolean leave(Player player) {
        if (player == null) {
            return false;
        }
        EventSession session = getSession(player);
        if (session == null) {
            MenuText.send(player, "event.not-in-event");
            return false;
        }
        String eventName = EventMenuText.name(player, session.getType());
        session.removePlayer(player.getUniqueId(), false, true);
        MenuText.send(player, "event.player-left", eventName);
        return true;
    }

    public boolean forceStart(CommandSender sender, EventSession session) {
        if (session == null || session.getState() == EventState.ENDED) {
            MenuText.send(sender, "event.no-active-events");
            return false;
        }
        if (session.getType() == EventType.TOURNAMENT) {
            TournamentMode mode = (TournamentMode) session.getMode();
            if (!mode.forceStart(session)) {
                MenuText.send(sender, "event.already-started");
                return false;
            }
            MenuText.send(sender, "event.force-started", session.getId());
            return true;
        }
        if (session.getState() != EventState.RECRUITING && session.getState() != EventState.PAIRING) {
            MenuText.send(sender, "event.already-started");
            return false;
        }
        session.cancelAllTasks();
        session.startGameplay();
        MenuText.send(sender, "event.force-started", session.getId());
        return true;
    }

    public boolean cancel(CommandSender sender, EventSession session) {
        if (session == null || session.getState() == EventState.ENDED) {
            MenuText.send(sender, "event.no-active-events");
            return false;
        }
        if (publicQueue.remove(session)) {
            session.setState(EventState.ENDED);
            MenuText.send(sender, "event.event-cancelled", EventMenuText.name(sender, session.getType()));
            return true;
        }
        boolean deferred = session.getMode().onCancelRequested(session, sender);
        if (deferred) {
            return true;
        }
        if (session.getType() != EventType.TOURNAMENT) {
            EventNotifier.broadcastGlobalOrSession(session, "event.event-cancelled", session.getType().getId());
        }
        session.end();
        return true;
    }

    // -------------------------------------------------------------------------
    // Periodic Scheduler (Main Thread, 1s)
    // -------------------------------------------------------------------------

    public void tick() {
        tryStartNextQueuedPublicEvent();
        tickSessions(new ArrayList<>(activePublicSessions));
        tickSessions(new ArrayList<>(activePartySessions.values()));
        if (npcManager != null) {
            npcManager.refreshHologram();
        }
    }

    private void tryStartNextQueuedPublicEvent() {
        while (!publicQueue.isEmpty()) {
            EventSession candidate = publicQueue.peekFirst();
            if (candidate == null) {
                break;
            }
            if (candidate.getHostUuid() != null) {
                Player host = Bukkit.getPlayer(candidate.getHostUuid());
                if (host == null || !host.isOnline()) {
                    publicQueue.pollFirst();
                    candidate.setState(EventState.ENDED);
                    continue;
                }
            }
            if (!canStartPublicEventNow(candidate.getType())) {
                break;
            }

            Optional<Arena> arenaOpt = allocateEventArena(candidate.getType());
            if (!arenaOpt.isPresent()) {
                publicQueue.pollFirst();
                candidate.setState(EventState.ENDED);
                Player host = candidate.getHostUuid() == null ? null : Bukkit.getPlayer(candidate.getHostUuid());
                if (host != null && host.isOnline()) {
                    MenuText.send(host, "event.no-arena-available", EventMenuText.name(host, candidate.getType()));
                }
                for (Player op : Bukkit.getOnlinePlayers()) {
                    if (op.isOp() && (host == null || !op.getUniqueId().equals(host.getUniqueId()))) {
                        MenuText.send(op, "event.no-arena-available", EventMenuText.name(op, candidate.getType()));
                    }
                }
                continue;
            }

            Arena arena = arenaOpt.get();
            if ((candidate.getType() == EventType.LMS || candidate.getType() == EventType.SKYWARS)
                    && (arena.getEventSpawns() == null || arena.getEventSpawns().isEmpty())) {
                releaseArenaQuietly(arena);
                publicQueue.pollFirst();
                candidate.setState(EventState.ENDED);
                continue;
            }

            publicQueue.pollFirst();
            candidate.setArena(arena);
            candidate.setState(EventState.RECRUITING);
            long countdownMillis = TimeUnit.SECONDS.toMillis(config.getPublicJoinCountdownSeconds());
            candidate.setRecruitingEndsAt(clock.getAsLong() + countdownMillis);
            candidate.resetBroadcastCounter();
            activePublicSessions.add(candidate);
            candidate.getMode().onRecruitingStart(candidate);
            EventNotifier.broadcastPublicEventInvite(candidate);
        }
    }

    private boolean canStartPublicEventNow(EventType type) {
        int runningOfType = 0;
        for (EventSession active : activePublicSessions) {
            if (active.getState() == EventState.ENDED) {
                continue;
            }
            // Only one arena-based public event recruits at a time to keep announcements tidy
            if (active.getType().usesDedicatedArena() && active.getState() == EventState.RECRUITING) {
                return false;
            }
            if (active.getType() == type) {
                runningOfType++;
            }
        }
        return runningOfType < config.getMaxInstances(type);
    }

    private void tickSessions(List<EventSession> sessions) {
        long now = clock.getAsLong();
        int broadcastInterval = config.getPublicBroadcastIntervalSeconds();

        for (EventSession session : sessions) {
            if (session.getState() == EventState.ENDED) {
                onSessionEnded(session);
                continue;
            }

            if (session.getType().usesDedicatedArena()) {
                if (session.getState() == EventState.RECRUITING) {
                    int max = session.getMaxPlayers();
                    if (now >= session.getRecruitingEndsAt()
                            || (max > 0 && session.getParticipants().size() >= max)) {
                        session.startGameplay();
                        continue;
                    }
                    if (session.getScope() == EventScope.PUBLIC
                            && session.incrementBroadcastCounter() >= broadcastInterval) {
                        session.resetBroadcastCounter();
                        EventNotifier.broadcastPublicEventInvite(session);
                    }
                } else if (session.getState() == EventState.RUNNING
                        && session.getOnlineParticipantCount() == 0) {
                    session.end();
                    continue;
                }
            }

            session.getMode().onTick(session);
        }
    }

    public void handleHostQuitFromQueue(UUID hostUuid) {
        if (hostUuid == null) {
            return;
        }
        Iterator<EventSession> it = publicQueue.iterator();
        while (it.hasNext()) {
            EventSession queued = it.next();
            if (hostUuid.equals(queued.getHostUuid())) {
                it.remove();
                queued.setState(EventState.ENDED);
            }
        }
    }

    private Optional<Arena> allocateEventArena(EventType type) {
        if (arenaProvider != null) {
            return arenaProvider.allocate(type);
        }
        if (plugin == null || plugin.getArenaHandler() == null) {
            return Optional.empty();
        }
        return plugin.getArenaHandler().allocateUnusedArena(
                schematic -> schematic.isEnabled() && schematic.getEventType() == type);
    }

    void releaseEventArena(Arena arena) {
        if (arena == null) {
            return;
        }
        if (arenaProvider != null) {
            arenaProvider.release(arena);
            return;
        }
        if (plugin != null && plugin.getArenaHandler() != null && arena.isInUse()) {
            plugin.getArenaHandler().releaseArena(arena);
        }
    }

    private void releaseArenaQuietly(Arena arena) {
        releaseEventArena(arena);
    }

    // -------------------------------------------------------------------------
    // Cooldowns
    // -------------------------------------------------------------------------

    public long getRemainingCooldownMillis(Player player) {
        if (player == null || player.isOp() || player.hasPermission(EventType.ADMIN_PERMISSION)) {
            return 0L;
        }
        if (config.getPublicHostCooldownSeconds() <= 0) {
            return 0L;
        }
        Long expiresAt = publicHostCooldowns.get(player.getUniqueId());
        if (expiresAt == null) {
            return 0L;
        }
        long remaining = expiresAt - clock.getAsLong();
        if (remaining <= 0L) {
            publicHostCooldowns.remove(player.getUniqueId());
            return 0L;
        }
        return remaining;
    }

    private void recordCooldown(Player host) {
        if (host == null || host.isOp() || host.hasPermission(EventType.ADMIN_PERMISSION)) {
            return;
        }
        int seconds = config.getPublicHostCooldownSeconds();
        if (seconds > 0) {
            publicHostCooldowns.put(host.getUniqueId(), clock.getAsLong() + TimeUnit.SECONDS.toMillis(seconds));
        }
    }

    public static String formatCooldown(long millis) {
        long seconds = Math.max(1L, (millis + 999L) / 1000L);
        long mins = seconds / 60L;
        long secs = seconds % 60L;
        if (mins > 0) {
            return mins + "m " + secs + "s";
        }
        return secs + "s";
    }

    // -------------------------------------------------------------------------
    // Queries (O(1) hot paths + session lookup)
    // -------------------------------------------------------------------------

    public EventSession getSession(Player player) {
        return player == null ? null : getSession(player.getUniqueId());
    }

    public EventSession getSession(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        EventSession session = playerSessionIndex.get(uuid);
        if (session != null && session.getState() == EventState.ENDED) {
            playerSessionIndex.remove(uuid, session);
            return null;
        }
        return session;
    }

    public boolean isInEventArena(Player player) {
        EventSession session = getSession(player);
        return session != null && session.isOccupyingArena();
    }

    public boolean isInAnyEvent(UUID uuid) {
        return getSession(uuid) != null;
    }

    public boolean isInTournament(UUID uuid) {
        EventSession session = getSession(uuid);
        return session != null && session.getType() == EventType.TOURNAMENT;
    }

    public boolean isInTournament(Party party) {
        if (party == null) {
            return false;
        }
        EventSession partySession = activePartySessions.get(party.getPartyId());
        if (partySession != null && partySession.getState() != EventState.ENDED) {
            return true;
        }
        EventSession publicTournament = getActivePublicTournament();
        if (publicTournament != null && publicTournament.getMode() instanceof TournamentMode) {
            return ((TournamentMode) publicTournament.getMode()).containsParty(party);
        }
        return false;
    }

    public boolean isInAnyEvent(Party party) {
        if (party == null) {
            return false;
        }
        if (activePartySessions.containsKey(party.getPartyId())) {
            return true;
        }
        for (UUID member : party.getMembers()) {
            if (isInAnyEvent(member)) {
                return true;
            }
        }
        return false;
    }

    public boolean isInTournament(Match match) {
        return match != null && match.getContext() != null && match.getContext().isTournamentMatch();
    }

    public EventSession getTournamentForMatch(Match match) {
        if (match == null || match.getContext() == null || !match.getContext().isTournamentMatch()) {
            return null;
        }
        UUID sessionUuid = match.getContext().getTournamentSessionId();
        if (sessionUuid == null) {
            return getActivePublicTournament();
        }
        for (EventSession session : activePublicSessions) {
            if (sessionUuid.equals(session.getSessionUuid())) {
                return session;
            }
        }
        for (EventSession session : activePartySessions.values()) {
            if (sessionUuid.equals(session.getSessionUuid())) {
                return session;
            }
        }
        return null;
    }

    public EventSession getActivePublicTournament() {
        for (EventSession session : activePublicSessions) {
            if (session.getType() == EventType.TOURNAMENT && session.getState() != EventState.ENDED) {
                return session;
            }
        }
        return null;
    }

    public EventSession getSessionById(int id) {
        for (EventSession session : activePublicSessions) {
            if (session.getId() == id) {
                return session;
            }
        }
        for (EventSession session : publicQueue) {
            if (session.getId() == id) {
                return session;
            }
        }
        for (EventSession session : activePartySessions.values()) {
            if (session.getId() == id) {
                return session;
            }
        }
        return null;
    }

    public List<EventSession> getActivePublicSessions() {
        List<EventSession> list = new ArrayList<>();
        for (EventSession session : activePublicSessions) {
            if (session.getState() != EventState.ENDED) {
                list.add(session);
            }
        }
        return Collections.unmodifiableList(list);
    }

    public List<EventSession> getQueuedPublicSessions() {
        return Collections.unmodifiableList(new ArrayList<>(publicQueue));
    }

    public List<EventSession> getAllActiveSessions() {
        List<EventSession> all = new ArrayList<>(getActivePublicSessions());
        for (EventSession session : activePartySessions.values()) {
            if (session.getState() != EventState.ENDED) {
                all.add(session);
            }
        }
        return Collections.unmodifiableList(all);
    }

    public List<EventSession> getRecruitingPublicSessions() {
        List<EventSession> recruiting = new ArrayList<>();
        for (EventSession session : activePublicSessions) {
            if (session.getState() == EventState.RECRUITING) {
                recruiting.add(session);
            } else if (session.getType() == EventType.TOURNAMENT
                    && session.getMode() instanceof TournamentMode
                    && ((TournamentMode) session.getMode()).isInInitialCountdown()) {
                recruiting.add(session);
            }
        }
        return recruiting;
    }
}
