package eu.bcz.micetpvp.match;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.bedfight.BedFightMatchData;
import eu.bcz.micetpvp.blockfight.BlockFightMatchData;
import eu.bcz.micetpvp.emeraldrush.EmeraldRushMatchData;
import eu.bcz.micetpvp.fireballfight.FireballFightMatchData;
import eu.bcz.micetpvp.skywars.SkyWarsMatchData;
import eu.bcz.micetpvp.topfight.TopFightMatchData;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import net.hylist.profile.KnockbackProfile;
import net.mineaus.lunar.api.LunarClientAPI;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.Sets;

import lombok.Getter;
import lombok.Setter;
import eu.bcz.micetpvp.elo.EloCalculator;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchSpectatorJoinEvent;
import eu.bcz.micetpvp.match.event.MatchSpectatorLeaveEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.match.replay.ReplayableAction;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import eu.bcz.micetpvp.util.InventoryUtils;
import eu.bcz.micetpvp.util.ItemListener;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.bcz.micetpvp.util.VisibilityUtils;
import org.spigotmc.SpigotConfig;

public final class Match {
    public java.util.Set<String> getMapRange() { return getContext().getMapRange(); }

    private static final int MATCH_END_DELAY_TICKS = 130;
    public static final int MAX_BLOCKED_HITS = 20;

    @Getter
    private final String _id = UUID.randomUUID().toString().substring(0, 7);

    @Getter
    private final transient UUID historyId = UUID.randomUUID();
    private transient boolean winsRecorded;

    /** Called on the server thread by the single win-settlement listener. */
    public boolean claimWinRecording() {
        if (winsRecorded) return false;
        winsRecorded = true;
        return true;
    }

    @Getter
    private final KitType kitType;
    @Getter
    private final Arena arena;
    @Getter
    private final List<MatchTeam> teams; // immutable so @Getter is ok
    private final Map<UUID, PostMatchPlayer> postMatchPlayers = new HashMap<>();
    private final Set<UUID> spectators = new HashSet<>();
    private transient UUID fallingPlayer;
    private transient UUID scoreElimination;
    private final transient Set<UUID> returnedToLobbyEarly = new HashSet<>();

    @Getter
    private MatchTeam winner;
    @Getter
    private MatchEndReason endReason;
    @Getter
    private MatchState state;
    @Getter
    private Date startedAt;
    @Getter
    private Date endedAt;
    @Getter
    private boolean ranked;

    // we track if matches should give a rematch diamond manually. previouly
    // we just checked if both teams had 1 player on them, but this wasn't
    // always accurate. Scenarios like a team split of a 3 man team (with one
    // sitting out) would get treated as a 1v1 when calculating rematches.
    // https://github.com/FrozenOrb/MicetPvP-SI/issues/19
    // this will also be set to false for ranked matches (which don't allow
    // rematches)
    @Getter
    private boolean allowRematches;
    @Getter
    @Setter
    private EloCalculator.Result eloChange;

    // this will keep track of blocks placed by players during this match.
    // it'll only be populated if the KitType allows building in the first place.
    private final Set<BlockVector> placedBlocks = new HashSet<>();
    private long navigationRevision;
    public long getNavigationRevision() { return navigationRevision; }
    public void navigationChanged() { navigationRevision++; }

    @Getter
    private final transient BedFightMatchData bedFightData;

    @Getter
    private final transient TopFightMatchData topFightData;

    @Getter
    private final transient FireballFightMatchData fireballFightData;

    @Getter
    private final transient BlockFightMatchData blockFightData;

    @Getter
    private final transient EmeraldRushMatchData emeraldRushData;

    @Getter
    private final transient SkyWarsMatchData skyWarsData;

    // we only spectators generate one message (either a join or a leave)
    // per match, to prevent spam. This tracks who has used their one message
    private final transient Set<UUID> spectatorMessagesUsed = new HashSet<>();

    @Getter
    private Map<UUID, UUID> lastHit = Maps.newHashMap();
    @Getter
    private Map<UUID, UUID> lastDamagers = Maps.newHashMap();
    @Getter
    private Map<UUID, Integer> combos = Maps.newHashMap();
    @Getter
    private Map<UUID, Integer> totalHits = Maps.newHashMap();
    @Getter
    private Map<UUID, Integer> blockedHits = Maps.newHashMap();
    @Getter
    private Map<UUID, Integer> criticalHits = Maps.newHashMap();
    @Getter
    private Map<UUID, Integer> longestCombo = Maps.newHashMap();
    @Getter
    private Map<UUID, Integer> missedPots = Maps.newHashMap();

    @Getter
    private Map<UUID, Double> thrownHp = Maps.newHashMap();
    @Getter
    private Map<UUID, Double> missedHp = Maps.newHashMap();
    @Getter
    private Map<UUID, Double> thrownDebuffs = Maps.newHashMap();
    @Getter
    private Map<UUID, Double> missedDebuffs = Maps.newHashMap();

    @Getter
    private List<ReplayableAction> replayableActions = Lists.newArrayList();

    @Getter
    private Set<UUID> allPlayers = Sets.newHashSet();

    @Getter
    private List<MatchTeam> matchTeams = Lists.newArrayList();

    @Getter
    private Set<UUID> winningPlayers;
    @Getter
    private Set<UUID> losingPlayers;

    @Getter private transient MatchContext context = MatchContext.GENERIC;
    private transient List<Location> ffaSpawns;

    void setContext(MatchContext context, List<Location> spawns) {
        this.context = context;
        this.ffaSpawns = spawns;
        if (context.isPartyReplayable() || context.isBotMatch()) allowRematches = false;
    }

    public Match(KitType kitType, Arena arena, List<MatchTeam> teams, boolean ranked, boolean allowRematches) {
        this(kitType, arena, teams, ranked, allowRematches, MatchContext.GENERIC, null, null);
    }

    Match(KitType kitType, Arena arena, List<MatchTeam> teams, boolean ranked, boolean allowRematches,
            MatchContext context, List<Location> spawns, KnockbackProfile selectedKbProfile) {
        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.arena = Preconditions.checkNotNull(arena, "arena");
        this.teams = ImmutableList.copyOf(teams);
        this.ranked = ranked;
        this.allowRematches = allowRematches;
        setContext(context, spawns);
        if (eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(kitType))
            Preconditions.checkNotNull(selectedKbProfile, "NoMisPlace KB profile");

        saveState();
        this.bedFightData = kitType.isBedFight() ? new BedFightMatchData(this) : null;
        this.topFightData = kitType.isTopFight() ? new TopFightMatchData(this) : null;
        this.fireballFightData = kitType.isFireballFight() ? new FireballFightMatchData(this) : null;
        this.blockFightData = kitType.isBlockFight() ? new BlockFightMatchData(this) : null;
        this.emeraldRushData = kitType.isEmeraldRush() ? new EmeraldRushMatchData(this) : null;
        this.skyWarsData = kitType.isSkyWars() ? new SkyWarsMatchData(this) : null;
        applyConfig(selectedKbProfile);
    }

    private void applyConfig(KnockbackProfile selectedKbProfile) {
        KnockbackProfile profile = eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(kitType)
                ? Preconditions.checkNotNull(selectedKbProfile, "NoMisPlace KB profile")
                : SpigotConfig.knockbackManager.getProfileByName(kitType.getKnockbackProfile());
        for (MatchTeam team : teams) {
            for (UUID playerUuid : team.getAllMembers()) {
                Player player = Bukkit.getPlayer(playerUuid);
                if (player != null) {
                    PatchedPlayerUtils.setKnockbackProfile(player, profile);
                }
            }
        }
    }

    private void saveState() {
        if (allowsBuilding())
            this.arena.takeSnapshot();
    }

    void startCountdown() {
        // Validation: Verify all players are online before starting
        for (MatchTeam team : this.getTeams()) {
            for (UUID playerUuid : team.getAllMembers()) {
                if (!team.isAlive(playerUuid))
                    continue;

                Player player = Bukkit.getPlayer(playerUuid);
                if (player == null || !player.isOnline()) {
                    MicetPvP.getInstance().getLogger()
                            .warning("Match start aborted: Player " + playerUuid + " offline/null.");

                    // The arena was allocated before this second-line validation.
                    MicetPvP.getInstance().getArenaHandler().releaseArena(arena);
                    MicetPvP.getInstance().getMatchHandler().removeMatch(this);

                    // Notify any online players
                    for (MatchTeam t : this.getTeams()) {
                        for (UUID uuid : t.getAllMembers()) {
                            Player p = Bukkit.getPlayer(uuid);
                            if (p != null) {
                                p.sendMessage(ChatColor.RED + "Match canceled: A player/bot failed to connect.");
                            }
                        }
                    }
                    return;
                }
            }
        }

        state = MatchState.COUNTDOWN;

        Map<UUID, Match> playingCache = MicetPvP.getInstance().getMatchHandler().getPlayingMatchCache();
        Set<Player> updateVisiblity = new HashSet<>();

        for (MatchTeam team : this.getTeams()) {
            for (UUID playerUuid : team.getAllMembers()) {

                if (!team.isAlive(playerUuid))
                    continue;

                Player player = Bukkit.getPlayer(playerUuid);

                playingCache.put(player.getUniqueId(), this);
                player.setMisplaceKit(null);

                Location spawn = getSpawnLocation(team);

                player.setAllowFlight(false);
                player.setFlying(false);

                player.teleport(spawn);
                player.getInventory().setHeldItemSlot(0);

                FrozenNametagHandler.reloadPlayer(player);
                FrozenNametagHandler.reloadOthersFor(player);

                /*
                 * For some reason, when a player is added to a team
                 * his checkmark (team identifier) is shown at the spawn
                 * location of the server, not where the player actually is.
                 *
                 * But for some gay reasons if I add the enemy team to my Lunar team
                 * it shows the checkmark correctly, and as expected, at the actual
                 * player's position... LunarAPI == State.HOMOSEXUAL
                 */
                if (org.bukkit.Bukkit.getPluginManager().isPluginEnabled("LunarClientAPI") && LunarClientAPI.INSTANCE().isAuthenticated(player)) {
                    try {
                        LunarClientAPI.INSTANCE().sendTeamMate(player,
                                matchTeams.toArray(new Player[matchTeams.size()]));
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }

                updateVisiblity.add(player);
                PatchedPlayerUtils.resetInventory(player, GameMode.SURVIVAL);
                Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);

                // PatchedPlayerUtils.setKnockbackProfile(player, kitType.getKnockbackProfile()
                // == null ? SpigotConfig.globalKbProfile.getName() :
                // kitType.getKnockbackProfile());
            }
        }

        // we wait to update visibility until everyone's been put in the player cache
        // then we update vis, otherwise the update code will see 'partial' views of the
        // match
        updateVisiblity.forEach(VisibilityUtils::updateVisibilityFlicker);

        Bukkit.getPluginManager().callEvent(new MatchCountdownStartEvent(this));

        new BukkitRunnable() {

            int countdownTimeRemaining = kitType.getId().equals("SUMO") ? 5 : 5;

            public void run() {
                if (state != MatchState.COUNTDOWN) {
                    cancel();
                    return;
                }

                if (countdownTimeRemaining == 0) {
                    playSoundAll(Sound.NOTE_PLING, 2F);
                    startMatch();
                    return; // so we don't send '0...' message
                } else if (countdownTimeRemaining <= 3) {
                    playSoundAll(Sound.NOTE_PLING, 1F);
                }

                if (countdownTimeRemaining == 1) {
                    runFixInvisibleForCaveUhc();
                }

                if (countdownTimeRemaining == 0) {
                    playSoundAll(Sound.NOTE_PLING, 2F);
                    startMatch();
                    return; // so we don't send '0...' message
                } else if (countdownTimeRemaining <= 3) {
                    playSoundAll(Sound.NOTE_PLING, 1F);
                }

                messageAll(MicetPvP.getInstance().getMessageConfig().get("match.countdown").replace("<time>",
                        String.valueOf(countdownTimeRemaining)));
                countdownTimeRemaining--;
            }

        }.runTaskTimer(MicetPvP.getInstance(), 0L, 20L);
    }

    private void runFixInvisibleForCaveUhc() {
        if (!"CAVEUHC".equalsIgnoreCase(kitType.getId())) {
            return;
        }

        EntitySyncUtils.repairMatchParticipants(this);

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (state == MatchState.COUNTDOWN || state == MatchState.IN_PROGRESS) {
                EntitySyncUtils.repairMatchParticipants(this);
            }
        }, 2L);
    }

    private void startMatch() {
        state = MatchState.IN_PROGRESS;
        startedAt = new Date();
        updateCoreCombatKit(kitType.getId());

        messageAll(MicetPvP.getInstance().getMessageConfig().get("match.starting"));
        Bukkit.getPluginManager().callEvent(new MatchStartEvent(this));
    }

    // Only match membership is supplied here; combat detection and packet delays live in the core.
    private void updateCoreCombatKit(String kit) {
        MatchHandler handler = MicetPvP.getInstance().getMatchHandler();
        for (MatchTeam team : teams) {
            for (UUID uuid : team.getAllMembers()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && handler.getMatchPlayingOrSpectating(player) == this
                        && (kit == null || team.isAlive(uuid))) {
                    player.setMisplaceKit(kit);
                }
            }
        }
    }

    public void endMatch(MatchEndReason reason) {
        // prevent duplicate endings
        if (state == MatchState.ENDING || state == MatchState.TERMINATED) {
            return;
        }

        state = MatchState.ENDING;
        eu.bcz.micetpvp.util.FancyPlayerInventory.closeMatch(this);
        updateCoreCombatKit(null);
        endedAt = new Date();
        endReason = reason;
        if (!context.isTournamentMatch()) {
            eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().register(this);
        }

        try {
            for (MatchTeam matchTeam : this.getTeams()) {
                for (UUID playerUuid : matchTeam.getAllMembers()) {
                    allPlayers.add(playerUuid);
                    // if (!matchTeam.isAlive(playerUuid))
                    // continue;
                    Player player = Bukkit.getPlayer(playerUuid);
                    
                    // Skip offline players
                    if (player == null || !player.isOnline()) {
                        continue;
                    }

                    capturePostMatchPlayer(player);

                    if (org.bukkit.Bukkit.getPluginManager().isPluginEnabled("LunarClientAPI") && LunarClientAPI.INSTANCE().isAuthenticated(player)) {
                        LunarClientAPI.INSTANCE().resetTeamMates(player);
                    }

                    if (context.isTournamentMatch()) {
                        eu.bcz.micetpvp.Micet.listener.MatchRequeueListener.removeData(playerUuid);
                        continue;
                    }
                    if (context.isBotParticipant(playerUuid) || eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().isBotInMatch(playerUuid)) {
                        eu.bcz.micetpvp.Micet.listener.MatchRequeueListener.removeData(playerUuid);
                        continue;
                    }
                    if (!context.isPartyReplayable() && !context.isBotMatch()
                            && !MicetPvP.getInstance().getPartyHandler().hasParty(player))
                        eu.bcz.micetpvp.Micet.listener.MatchRequeueListener.pushData(player.getUniqueId(), kitType,
                            isRanked(), context.getKbSelection(), context.getBuildUhcMode());

                    if (MicetPvP.getInstance().getPostMatchItemController() != null
                            && MicetPvP.getInstance().getPostMatchItemController().begin(player, this)) {
                        continue;
                    }

                    try {
                        // Delay giving items by a few ticks to allow for respawn logic / inventory resets to complete
                        // especially for dead players.
                        new org.bukkit.scheduler.BukkitRunnable() {
                            @Override
                            public void run() {
                                if (!player.isOnline() || !isWaitingInPostMatch(player)) {
                                    return;
                                }

                                try {
                                    // Give Rematch and Requeue items without clearing the post-match inventory.
                                    // These items replace only the slots they are assigned to.
            
                                    if (context.isPartyReplayable() || MicetPvP.getInstance().getPartyHandler().hasParty(player)) {
                                        eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().refresh(player);
                                        PostMatchItems.applyReturnToLobbyItem(player, 2);
                                        return;
                                    }

                                    PostMatchItems.applyInitialRequeueItems(player, allowRematches);
                                } catch (Exception e) {
                                    e.printStackTrace();
                                }
                            }
                        }.runTaskLater(MicetPvP.getInstance(), 10L);

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }

            messageAll(MicetPvP.getInstance().getMessageConfig().get("match.ended"));
            Bukkit.getPluginManager().callEvent(new MatchEndEvent(this));
        } catch (

        Exception ex) {
            ex.printStackTrace();
        }

        MicetPvP plugin = MicetPvP.getInstance();
        if (plugin != null && plugin.isEnabled()) {
            Bukkit.getScheduler().runTaskLater(plugin, this::terminateMatch, MATCH_END_DELAY_TICKS);
        } else {
            this.terminateMatch();
        }
    }

    private void terminateMatch() {
        // prevent double terminations
        if (state == MatchState.TERMINATED) {
            return;
        }

        state = MatchState.TERMINATED;
        updateCoreCombatKit(null);

        // if the match ends before the countdown ends
        // we have to set this to avoid a NPE in Date#from
        if (startedAt == null) {
            startedAt = new Date();
        }

        // if endedAt wasn't set before (if terminateMatch was called directly)
        // we want to make sure we set an ending time. Otherwise we keep the
        // technically more accurate time set in endMatch
        if (endedAt == null) {
            endedAt = new Date();
        }

        if (winner == null) {
            // A duration-limit draw has no winner or loser. Empty result sets
            // prevent statistics listeners from recording a win/loss for either side.
            this.winningPlayers = ImmutableSet.of();
            this.losingPlayers = ImmutableSet.of();
        } else {
            this.winningPlayers = winner.getAllMembers();
            this.losingPlayers = teams.stream().filter(team -> team != winner)
                    .flatMap(team -> team.getAllMembers().stream()).collect(Collectors.toSet());
        }

        Bukkit.getPluginManager().callEvent(new MatchTerminateEvent(this));

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();

        Map<UUID, Match> playingCache = matchHandler.getPlayingMatchCache();
        Map<UUID, Match> spectateCache = matchHandler.getSpectatingMatchCache();

        if (allowsBuilding())
            arena.restore();
        MicetPvP.getInstance().getArenaHandler().releaseArena(arena);
        matchHandler.removeMatch(this);

        getTeams().forEach(team -> {
            team.getAllMembers().forEach(player -> {
                if (team.isAlive(player)) {
                    // Only remove from cache if the match they are in is THIS match
                    playingCache.remove(player, this);
                    spectateCache.remove(player, this);
                    
                    Player onlinePlayer = Bukkit.getPlayer(player);
                    if (returnedToLobbyEarly.contains(player)) {
                        return;
                    }

                    // Only return to lobby if the player is not already in a new match
                    if (onlinePlayer != null && !matchHandler.isPlayingOrSpectatingMatch(onlinePlayer)) {
                        lobbyHandler.returnToLobby(onlinePlayer);
                    }
                }
            });
        });

        spectators.forEach(player -> {
            Player onlinePlayer = Bukkit.getPlayer(player);
            if (onlinePlayer != null) {
                // Only remove from cache if the match they are in is THIS match
                playingCache.remove(player, this);
                spectateCache.remove(player, this);
                
                // Only return to lobby if the player is not already in a new match
                if (!matchHandler.isPlayingOrSpectatingMatch(onlinePlayer)) {
                    lobbyHandler.returnToLobby(onlinePlayer);
                }
            } else {
                 // Clean up offline players too
                 playingCache.remove(player, this);
                 spectateCache.remove(player, this);
            }
        });
    }

    public Set<UUID> getSpectators() {
        return spectators;
    }

    public Map<UUID, PostMatchPlayer> getPostMatchPlayers() {
        return ImmutableMap.copyOf(postMatchPlayers);
    }

    public boolean hasBlockHitReductionAvailable(UUID playerUuid) {
        return blockedHits.getOrDefault(playerUuid, 0) < MAX_BLOCKED_HITS;
    }

    public void recordBlockedHit(UUID playerUuid) {
        if (!hasBlockHitReductionAvailable(playerUuid)) {
            return;
        }

        blockedHits.put(playerUuid, blockedHits.getOrDefault(playerUuid, 0) + 1);
    }

    public void finishWithWinner(MatchTeam winningTeam, MatchEndReason reason) {
        if (winningTeam == null || state == MatchState.ENDING || state == MatchState.TERMINATED) {
            return;
        }
        this.winner = winningTeam;
        endMatch(reason);
    }

    private void checkEnded() {
        checkEnded(MatchEndReason.ENEMIES_ELIMINATED);
    }

    private void checkEnded(MatchEndReason reason) {
        if (state == MatchState.ENDING || state == MatchState.TERMINATED) {
            return;
        }

        List<MatchTeam> teamsAlive = new ArrayList<>();

        for (MatchTeam team : teams) {
            if (!team.getAliveMembers().isEmpty()) {
                teamsAlive.add(team);
            }
        }

        if (teamsAlive.size() == 1) {
            this.winner = teamsAlive.get(0);
            endMatch(reason);
        }
    }

    public boolean isSpectator(UUID uuid) {
        return spectators.contains(uuid);
    }

    public boolean isRespawning(Player player) {
        return player != null && isRespawning(player.getUniqueId());
    }

    public boolean isRespawning(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        return (bedFightData != null && bedFightData.isRespawning(uuid))
                || (fireballFightData != null && fireballFightData.isRespawning(uuid))
                || (emeraldRushData != null && emeraldRushData.isRespawning(uuid));
    }

    public void addSpectator(Player player, Player target) {
        addSpectator(player, target, false);
    }

    // fromMatch indicates if they were a player immediately before spectating.
    // we use this for things like teleporting and messages
    public void addSpectator(Player player, Player target, boolean fromMatch) {
        if (!fromMatch && (state == MatchState.ENDING || state == MatchState.TERMINATED)) {
            player.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.no-longer-available"));
            return;
        }

        Map<UUID, Match> spectateCache = MicetPvP.getInstance().getMatchHandler().getSpectatingMatchCache();

        spectateCache.put(player.getUniqueId(), this);
        spectators.add(player.getUniqueId());
        player.setMisplaceKit(null);

        if (!fromMatch) {
            Location tpTo = arena.getSpectatorSpawn();

            if (target != null) {
                // we tp them a bit up so they're not inside of their target
                tpTo = target.getLocation().clone().add(0, 1.5, 0);
            }

            player.teleport(tpTo);
            player.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.spectator-now-spectating")
                    .replace("<target>", getSimpleDescription(true)));
            sendSpectatorMessage(player, MicetPvP.getInstance().getMessageConfig().get("match.spectator-join")
                    .replace("<player>", player.getName()));
        } else {
            // so players don't accidentally click the item to stop spectating
            player.getInventory().setHeldItemSlot(0);
        }

        FrozenNametagHandler.reloadPlayer(player);
        FrozenNametagHandler.reloadOthersFor(player);

        VisibilityUtils.updateVisibility(player);
        
        // In-match deaths and BedFight respawn waits stay in SURVIVAL so the client
        // never spams "gameMode.changed". Active external spectators (/spec,
        // spectate menu, /follow, etc.) use CREATIVE for full mobility.
        GameMode spectatorGameMode = fromMatch ? GameMode.SURVIVAL : GameMode.CREATIVE;
        PatchedPlayerUtils.resetInventory(player, spectatorGameMode, true);
        
        // Only skip the delayed inventory reset (which clears inventory) if ending
        // This preserves the rematch/requeue items given in endMatch
        if (state != MatchState.ENDING) {
            InventoryUtils.resetInventoryDelayed(player);
        }
        
        // resetInventory grounded the player. The three respawn modes enable
        // flight themselves when entering their countdown, never on elimination.
        if (!fromMatch) {
            player.setAllowFlight(true);
            player.setFlying(true);
        }
        
        // Only add cooldown if not in ENDING state - allows immediate use of rematch/requeue items
        if (state != MatchState.ENDING) {
            ItemListener.addButtonCooldown(player, 1_500);
        }

        Bukkit.getPluginManager().callEvent(new MatchSpectatorJoinEvent(player, this));
    }

    public void removeSpectator(Player player) {
        removeSpectator(player, true);
    }

    public void removeSpectator(Player player, boolean returnToLobby) {
        removeSpectator(player, returnToLobby, true);
    }

    /**
     * Removes a spectator while optionally suppressing the normal public leave
     * message. BedFight uses the silent path when a temporary spectator respawns.
     */
    public void removeSpectator(Player player, boolean returnToLobby, boolean announceDeparture) {
        Map<UUID, Match> spectateCache = MicetPvP.getInstance().getMatchHandler().getSpectatingMatchCache();

        spectateCache.remove(player.getUniqueId());
        spectators.remove(player.getUniqueId());
        ItemListener.addButtonCooldown(player, 1_500);

        if (announceDeparture) {
            sendSpectatorMessage(player,
                    ChatColor.AQUA + player.getName() + ChatColor.WHITE + " is no longer spectating.");
        }

        if (returnToLobby) {
            MicetPvP.getInstance().getLobbyHandler().returnToLobby(player);
        }

        Bukkit.getPluginManager().callEvent(new MatchSpectatorLeaveEvent(player, this));
    }

    private void sendSpectatorMessage(Player spectator, String message) {
        // see comment on spectatorMessagesUsed field for more
        if (spectator.hasMetadata("ModMode") || !spectatorMessagesUsed.add(spectator.getUniqueId())) {
            return;
        }

        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online == spectator) {
                continue;
            }

            boolean sameMatch = isSpectator(online.getUniqueId()) || getTeam(online.getUniqueId()) != null;
            boolean spectatorMessagesEnabled = settingHandler.getSetting(online, Setting.SHOW_SPECTATOR_JOIN_MESSAGES);

            if (sameMatch && spectatorMessagesEnabled) {
                online.sendMessage(message);
            }
        }
    }

    // PlayerMoveEvent still exposes the previous position through getLocation().
    // Carry the threshold crossing through the synchronous death event. In
    // BlockFight the same penalty can also eliminate teammates on solid ground.
    public void handleVoidFall(Player player) {
        UUID previous = fallingPlayer;
        fallingPlayer = player.getUniqueId();
        try {
            MatchTeam team = getTeam(fallingPlayer);
            if (bedFightData != null && team != null && bedFightData.isBedAlive(team)) {
                bedFightData.handleNonFinalDeath(player, null);
            } else if (fireballFightData != null && team != null && fireballFightData.isBedAlive(team)) {
                fireballFightData.handleNonFinalDeath(player, null);
            } else if (emeraldRushData != null && team != null && !emeraldRushData.isFinalLife(team)) {
                emeraldRushData.handleNonFinalDeath(player, null);
            } else if (blockFightData != null) {
                blockFightData.handleVoidFall(player);
            } else {
                player.setHealth(0.0D);
            }
        } finally {
            fallingPlayer = previous;
        }
    }

    // A winning point can trigger synchronous death events for an entire team.
    // The scorer has already sent the point sound, independently of those deaths.
    public void eliminateOnScore(Player player) {
        UUID previous = scoreElimination;
        scoreElimination = player.getUniqueId();
        try {
            player.setHealth(0.0D);
        } finally {
            scoreElimination = previous;
        }
    }

    public boolean isScoreElimination(Player player) {
        return player.getUniqueId().equals(scoreElimination);
    }

    public boolean isHandlingVoidFall(Player player) {
        return player.getUniqueId().equals(fallingPlayer);
    }

    public boolean isVoidFall(Player player, int voidY) {
        // Temporary deaths already have a respawn flight path based on the player's position.
        if (isHandlingVoidFall(player) && !isRespawning(player)) return true;
        int y = player.getLocation().getBlockY();
        return y <= voidY || y < arena.getBounds().getLowerY();
    }

    public Location getSpectatorReturn(Player player) {
        UUID uuid = player.getUniqueId();
        MatchTeam team = getPreviousTeam(uuid);
        if (team != null && isSpectator(uuid) && !isRespawning(uuid)) {
            // The spectator spawn can be suspended over the void.
            return getSpawnLocation(team);
        }
        return arena.getSpectatorSpawn();
    }

    public void teleportAfterDeath(Player player, boolean inVoid) {
        Location target = inVoid ? getSpectatorReturn(player) : player.getLocation().add(0, 2, 0);
        if (target != null) player.teleport(target);
    }

    public void markDead(Player player) {
        MatchTeam team = getTeam(player.getUniqueId());

        if (team == null) {
            return;
        }

        Map<UUID, Match> playingCache = MicetPvP.getInstance().getMatchHandler().getPlayingMatchCache();

        team.markDead(player.getUniqueId());
        player.setMisplaceKit(null);
        playingCache.remove(player.getUniqueId());

        capturePostMatchPlayer(player);
        checkEnded();
    }

    public void markOfflineDead(UUID playerUuid) {
        MatchTeam team = getTeam(playerUuid);
        if (team == null) {
            return;
        }
        team.markDead(playerUuid);
        MicetPvP.getInstance().getMatchHandler().getPlayingMatchCache().remove(playerUuid, this);
        checkEnded();
    }

    /**
     * Eliminates only the player who forfeited. Their team loses only when that
     * player was its final alive member, matching the normal team-elimination flow.
     */
    public boolean forfeit(Player player) {
        if (state != MatchState.COUNTDOWN && state != MatchState.IN_PROGRESS) {
            return false;
        }

        MatchTeam forfeitingTeam = getTeam(player.getUniqueId());
        if (forfeitingTeam == null) {
            return false;
        }

        Map<UUID, Match> playingCache = MicetPvP.getInstance().getMatchHandler().getPlayingMatchCache();

        forfeitingTeam.markDead(player.getUniqueId());
        player.setMisplaceKit(null);
        playingCache.remove(player.getUniqueId(), this);
        capturePostMatchPlayer(player);

        checkEnded(MatchEndReason.FORFEIT);
        return true;
    }

    /**
     * Detaches a participant from this match during the post-match waiting phase
     * and returns them to the lobby without changing the already-decided result.
     */
    public boolean returnPostMatchPlayerToLobby(Player player) {
        if (state != MatchState.ENDING && state != MatchState.TERMINATED) {
            return false;
        }

        UUID playerUuid = player.getUniqueId();
        if (getPreviousTeam(playerUuid) == null) {
            return false;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        matchHandler.getPlayingMatchCache().remove(playerUuid, this);
        matchHandler.getSpectatingMatchCache().remove(playerUuid, this);
        boolean wasSpectating = spectators.remove(playerUuid);
        returnedToLobbyEarly.add(playerUuid);

        if (wasSpectating) {
            Bukkit.getPluginManager().callEvent(new MatchSpectatorLeaveEvent(player, this));
        }

        PostMatchItems.clearReturnToLobbyItem(player);
        MicetPvP.getInstance().getLobbyHandler().returnToLobby(player);
        return true;
    }

    private boolean isWaitingInPostMatch(Player player) {
        if (state != MatchState.ENDING && state != MatchState.TERMINATED) {
            return false;
        }

        Match attachedMatch = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        return attachedMatch == this && getPreviousTeam(player.getUniqueId()) != null;
    }

    private void capturePostMatchPlayer(Player player) {
        postMatchPlayers.computeIfAbsent(player.getUniqueId(),
                ignored -> new PostMatchPlayer(player, kitType, kitType.getHealingMethod(),
                        totalHits.getOrDefault(player.getUniqueId(), 0),
                        blockedHits.getOrDefault(player.getUniqueId(), 0),
                        criticalHits.getOrDefault(player.getUniqueId(), 0),
                        longestCombo.getOrDefault(player.getUniqueId(), 0),
                        missedPots.getOrDefault(player.getUniqueId(), 0),
                        thrownHp.getOrDefault(player.getUniqueId(), 0.0D),
                        missedHp.getOrDefault(player.getUniqueId(), 0.0D),
                        thrownDebuffs.getOrDefault(player.getUniqueId(), 0.0D),
                        missedDebuffs.getOrDefault(player.getUniqueId(), 0.0D)));
    }

    public MatchTeam getTeam(UUID playerUuid) {
        for (MatchTeam team : teams) {
            if (team.isAlive(playerUuid)) {
                return team;
            }
        }

        return null;
    }

    public MatchTeam getPreviousTeam(UUID playerUuid) {
        for (MatchTeam team : teams) {
            if (team.getAllMembers().contains(playerUuid)) {
                return team;
            }
        }

        return null;
    }

    /**
     * Resolves the same grounded team spawn used at initial match setup. BedFight
     * reuses it after the three-second respawn delay.
     */
    public Location getSpawnLocation(MatchTeam team) {
        if (context.isPartyFfa()) return ffaSpawns.get(teams.indexOf(team)).clone();
        Location spawn = (team == teams.get(0) ? arena.getTeam1Spawn() : arena.getTeam2Spawn()).clone();
        Vector oldDirection = spawn.getDirection();

        Block block = spawn.getBlock();
        while (block.getRelative(BlockFace.DOWN).getType() == Material.AIR) {
            block = block.getRelative(BlockFace.DOWN);
            if (block.getY() <= 0) {
                block = spawn.getBlock();
                break;
            }
        }

        spawn = block.getLocation();
        spawn.setDirection(oldDirection);
        return spawn.add(0.5, 0, 0.5);
    }

    public boolean allowsBuilding() {
        return kitType.isBuildingAllowed() || kitType.isBedFight() || kitType.isTopFight()
                || kitType.isFireballFight() || kitType.isBlockFight()
                || kitType.isEmeraldRush() || kitType.isSkyWars() || kitType.isFinalUhc();
    }

    /**
     * Creates a simple, one line description of this match This will include two
     * players (if a 1v1) or player counts and the kit type
     *
     * @return A simple description of this match
     */
    public String getSimpleDescription(boolean includeRankedUnranked) {
        String players;

        if (teams.size() == 2 && !context.isPartyFfa()) {
            MatchTeam teamA = teams.get(0);
            MatchTeam teamB = teams.get(1);

            if (teamA.getAliveMembers().size() == 1 && teamB.getAliveMembers().size() == 1) {
                String nameA = MicetPvP.getInstance().getUuidCache().name(teamA.getFirstAliveMember());
                String nameB = MicetPvP.getInstance().getUuidCache().name(teamB.getFirstAliveMember());

                players = nameA + " vs " + nameB;
            } else {
                players = teamA.getAliveMembers().size() + " vs " + teamB.getAliveMembers().size();
            }
        } else {
            int numTotalPlayers = 0;

            for (MatchTeam team : teams) {
                numTotalPlayers += team.getAliveMembers().size();
            }

            players = numTotalPlayers + (context.isPartyFfa() ? " player Party FFA" : " player fight");
        }

        if (includeRankedUnranked) {
            String rankedStr = ranked ? "Ranked" : "Unranked";
            return players + " (" + rankedStr + " " + kitType.getDisplayName() + ")";
        } else {
            return players;
        }
    }

    /**
     * Sends a basic chat message to all alive participants and spectators
     *
     * @param message
     *                the message to send
     */
    public void messageAll(String message) {
        messageAlive(message);
        messageSpectators(message);
    }

    /**
     * Plays a sound for all alive participants and spectators
     *
     * @param sound
     *              the Sound to play
     * @param pitch
     *              the pitch to play the provided sound at
     */
    public void playSoundAll(Sound sound, float pitch) {
        playSoundAlive(sound, pitch);
        playSoundSpectators(sound, pitch);
    }

    /**
     * Sends a basic chat message to all spectators
     *
     * @param message
     *                the message to send
     */
    public void messageSpectators(String message) {
        for (UUID spectator : spectators) {
            Player spectatorBukkit = Bukkit.getPlayer(spectator);

            if (spectatorBukkit != null) {
                spectatorBukkit.sendMessage(message);
            }
        }
    }

    /**
     * Plays a sound for all spectators
     *
     * @param sound
     *              the Sound to play
     * @param pitch
     *              the pitch to play the provided sound at
     */
    public void playSoundSpectators(Sound sound, float pitch) {
        for (UUID spectator : spectators) {
            Player spectatorBukkit = Bukkit.getPlayer(spectator);

            if (spectatorBukkit != null) {
                spectatorBukkit.playSound(spectatorBukkit.getEyeLocation(), sound, 10F, pitch);
            }
        }
    }

    /**
     * Sends a basic chat message to all alive participants
     *
     * @see MatchTeam#messageAlive(String)
     * @param message
     *                the message to send
     */
    public void messageAlive(String message) {
        for (MatchTeam team : teams) {
            team.messageAlive(message);
        }
    }

    /**
     * Plays a sound for all alive participants
     *
     * @param sound
     *              the Sound to play
     * @param pitch
     *              the pitch to play the provided sound at
     */
    public void playSoundAlive(Sound sound, float pitch) {
        for (MatchTeam team : teams) {
            team.playSoundAlive(sound, pitch);
        }
    }

    /**
     * Records a placed block during this match. Used to keep track of which blocks
     * can be broken.
     */
    /** A defensive copy of server-authorized edit candidates, including formed blocks. */
    public Set<BlockVector> getNavigationCandidates() {
        Set<BlockVector> result = new HashSet<>(placedBlocks);
        if (bedFightData != null) result.addAll(bedFightData.getNavigationCandidates());
        return result;
    }

    public void recordPlacedBlock(Block block) {
        placedBlocks.add(block.getLocation().toVector().toBlockVector());
        navigationChanged();
    }

    public boolean isPlacedBlock(Block block) {
        return block != null && placedBlocks.contains(block.getLocation().toVector().toBlockVector());
    }

    public void unrecordPlacedBlock(Block block) {
        if (block != null && placedBlocks.remove(block.getLocation().toVector().toBlockVector())) {
            navigationChanged();
        }
    }

    /**
     * Checks if a block can be broken in this match. Only used if the KitType
     * allows building.
     */
    public boolean canBeBroken(Block block) {
        if (kitType.isBedFight()) {
            return bedFightData != null && (bedFightData.isBedOrOriginalDefence(block)
                    || placedBlocks.contains(block.getLocation().toVector().toBlockVector()));
        }
        if (kitType.isFireballFight()) {
            return fireballFightData != null && (fireballFightData.isBedOrOriginalDefence(block)
                    || placedBlocks.contains(block.getLocation().toVector().toBlockVector()));
        }
        if (kitType.isBlockFight()) {
            return placedBlocks.contains(block.getLocation().toVector().toBlockVector());
        }
        if (kitType.isEmeraldRush()) {
            return emeraldRushData != null && (emeraldRushData.isLifeBlock(block)
                    || placedBlocks.contains(block.getLocation().toVector().toBlockVector()));
        }
        if (kitType.isSkyWars()) {
            return block.getType() != Material.BEDROCK;
        }

        return (kitType.getId().equals("SPLEEF") && (block.getType() == Material.SNOW_BLOCK
                || block.getType() == Material.GRASS || block.getType() == Material.DIRT))
                || kitType.getId().equals("CAVEUHC")
                || placedBlocks.contains(block.getLocation().toVector().toBlockVector());
    }

}
