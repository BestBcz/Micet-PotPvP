package eu.bcz.micetpvp.match;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.bedfight.BedFightListener;
import eu.bcz.micetpvp.blockfight.BlockFightListener;
import eu.bcz.micetpvp.emeraldrush.EmeraldRushListener;
import eu.bcz.micetpvp.fireballfight.FireballFightListener;
import eu.bcz.micetpvp.mode.shared.FireballLookSync;
import eu.bcz.micetpvp.skywars.SkyWarsListener;
import eu.bcz.micetpvp.topfight.TopFightListener;
import eu.bcz.micetpvp.match.listener.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.google.common.collect.ImmutableSet;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import eu.bcz.micetpvp.kittype.KitType;

public final class MatchHandler {

    public static final String MONGO_COLLECTION_NAME = "matches";

    private final Set<Match> hostedMatches = Collections.newSetFromMap(new ConcurrentHashMap<>());

    @Getter @Setter private boolean rankedMatchesDisabled;
    @Getter @Setter private boolean unrankedMatchesDisabled;

    // these two maps are one of my least favorite bits of code in the match module, but
    // they let us run O(1) lookups of player matches, so we absolutely should keep them.
    // we do, however, have to be very careful to keep them updated with the "actuaL" data.
    // if we ever have issues with these, we have /pstatus to compare the "actual" data (O(n) scan)
    // with the O(1) data here
    @Getter(AccessLevel.PACKAGE) private final Map<UUID, Match> playingMatchCache = new ConcurrentHashMap<>();
    @Getter(AccessLevel.PACKAGE) private final Map<UUID, Match> spectatingMatchCache = new ConcurrentHashMap<>();

    public MatchHandler() {
        Bukkit.getPluginManager().registerEvents(new GoldenHeadListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new KitSelectionListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchBlockPickupListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchBuildListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new CaveUhcEntityRepairListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new CaveUhcSneakListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchComboListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchCountdownListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchDeathMessageListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchDurationLimitListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchEnderPearlDamageListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(
                new MatchFreezeListener(MicetPvP.getInstance().getPlayerFreezeHandler()), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new BedFightListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new TopFightListener(), MicetPvP.getInstance());
        FireballLookSync lookSync = FireballLookSync.register(MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new FireballFightListener(lookSync), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new BlockFightListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new EmeraldRushListener(lookSync), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new SkyWarsListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchGeneralListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new eu.bcz.micetpvp.builduhc.BuildUhcBowListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchHardcoreHealingListener(), MicetPvP.getInstance());
        MatchHealthDisplayListener healthDisplayListener = new MatchHealthDisplayListener();
        Bukkit.getPluginManager().registerEvents(healthDisplayListener, MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchPartySpectateListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchRodListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchSoupListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchStatsListener(healthDisplayListener), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new MatchWizardListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new PostMatchReturnItemListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new SpectatorItemListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new SpectatorPreventionListener(), MicetPvP.getInstance());
    }

    public Match startMatch(List<MatchTeam> teams, KitType kitType, boolean ranked, boolean allowRematches) {
        return startMatch(teams, kitType, ranked, allowRematches, MatchContext.GENERIC);
    }

    public Match startMatch(List<MatchTeam> teams, KitType kitType, boolean ranked, boolean allowRematches,
            MatchContext context) {
        return startMatch(teams, kitType, ranked, allowRematches, context, context.getMapRange());
    }

    public Match startMatch(List<MatchTeam> teams, KitType kitType, boolean ranked, boolean allowRematches,
            MatchContext context, java.util.Set<String> mapRange) {
        eu.bcz.micetpvp.match.wins.MatchWinService wins = MicetPvP.getInstance().getMatchWinService();
        boolean botMatch = context.isBotMatch() || teams.stream().anyMatch(team ->
                eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.hasBots(team.getAllMembers()));
        if (!botMatch && wins != null && !wins.isReady()) {
            for (MatchTeam team : teams) for (UUID uuid : team.getAllMembers()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null) player.sendMessage(org.bukkit.ChatColor.RED + "服务器正在初始化，请稍后再开始对局。");
            }
            return null;
        }
        context = context.withMapRange(mapRange);
        final java.util.Set<String> range = context.getMapRange();
        if (teams.size() < 2) return null;
        if (context.isPartyFfa() && (kitType.isBedFight() || kitType.isFireballFight() || kitType.isEmeraldRush())) return null;
        if ((kitType.isBedFight() || kitType.isFireballFight() || kitType.isEmeraldRush()) && teams.size() != 2) {
            throw new IllegalArgumentException(kitType.getDisplayName() + " requires exactly two teams.");
        }


        // Validate all participants before touching match caches or allocating an arena.
        // Keeping the player references also prevents a null lookup during this startup pass.
        Map<UUID, Player> onlinePlayers = new HashMap<>();

        for (MatchTeam team : teams) {
            for (UUID member : team.getAllMembers()) {
                Player memberPlayer = Bukkit.getPlayer(member);

                if (memberPlayer == null || !memberPlayer.isOnline()) {
                    MicetPvP.getInstance().getLogger().warning(
                            "Failed to start match: participant " + member + " is no longer online.");
                    return null;
                }

                onlinePlayers.put(member, memberPlayer);
            }
        }

        net.hylist.profile.KnockbackProfile selectedKbProfile = null;
        if (eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(kitType)) {
            eu.bcz.micetpvp.nomisplace.KbSelection selected = context.getKbSelection();
            if (selected != null) selectedKbProfile = selected.resolve();
            if (selectedKbProfile == null) {
                String message = selected == null ? "Please select a NoMisPlace KB before starting."
                        : "KB profile '" + selected.getDisplayName() + "' is missing. Match not started.";
                for (Player player : onlinePlayers.values()) player.sendMessage(org.bukkit.ChatColor.RED + message);
                return null;
            }
        }

        boolean anyOps = false;

        for (MatchTeam team : teams) {
            for (UUID member : team.getAllMembers()) {
                Player memberPlayer = onlinePlayers.get(member);

                if (!anyOps && memberPlayer.isOp()) {
                    anyOps = true;
                }

                // Check if player is in a match
                Match existingMatch = getMatchPlayingOrSpectating(memberPlayer);
                if (existingMatch != null) {
                    // Allow starting new match if the existing match is ending
                    if (existingMatch.getState() == MatchState.ENDING || existingMatch.getState() == MatchState.TERMINATED) {
                        // Detach only after arena and spawn validation succeeds.
                    } else {
                        throw new IllegalArgumentException(MicetPvP.getInstance().getUuidCache().name(member) + " is already in a match!");
                    }
                }
            }
        }

        if (!anyOps) {
            if (ranked && rankedMatchesDisabled) {
                throw new IllegalArgumentException("Ranked match creation is disabled!");
            } else if (unrankedMatchesDisabled) {
                for (Player player : onlinePlayers.values()) player.sendMessage(org.bukkit.ChatColor.RED + "Unranked match creation is disabled!");
                return null;
            }
        }

        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        long matchSize = teams.stream()
                .mapToInt(t -> t.getAllMembers().size())
                .sum();

        // the CaveUHC-only logic here was often a source of confusion while
        // this code was being written. below is a table of the desired
        // results / if a match can run in a given arena
        //
        //              Arena is CaveUHC only    Arena is not CaveUHC only
        //  Is CaveUHC           Yes                           Yes
        // Not CaveUHC           No                            Yes
        //
        // the left side of the or statement covers the top row, and the
        // right side covers the right side
        Optional<Arena> openArenaOpt = arenaHandler.allocateUnusedArena(schematic ->
                canAllocateSchematic(kitType, schematic, matchSize, ranked, range));

        if (!openArenaOpt.isPresent()) {
            if (range != null) for (Player player : onlinePlayers.values())
                player.sendMessage(org.bukkit.ChatColor.RED + "所选地图没有可用实例或已失效，请重新选择或稍后重试。");
            MicetPvP.getInstance().getLogger().warning("Failed to start match: No open arenas found");
            return null;
        }

        List<org.bukkit.Location> spawns = context.isPartyFfa()
                ? resolveFfaSpawns(kitType, openArenaOpt.get(), teams.size()) : null;
        if (context.isPartyFfa() && spawns == null) {
            arenaHandler.releaseArena(openArenaOpt.get());
            for (Player player : onlinePlayers.values())
                player.sendMessage(org.bukkit.ChatColor.RED + "Cannot start Party FFA: no safe ground around arena center.");
            return null;
        }
        Match match = new Match(kitType, openArenaOpt.get(), teams, ranked, allowRematches,
                context, spawns, selectedKbProfile);

        for (UUID member : onlinePlayers.keySet()) {
            Match previous = getMatchPlayingOrSpectating(onlinePlayers.get(member));
            if (previous != null) {
                playingMatchCache.remove(member, previous);
                spectatingMatchCache.remove(member, previous);
                previous.getSpectators().remove(member);
            }
            eu.bcz.micetpvp.Micet.listener.MatchRequeueListener.removeData(member);
            eu.bcz.micetpvp.party.Party party = MicetPvP.getInstance().getPartyHandler().getParty(member);
            if (party != null) eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().invalidate(party.getPartyId());
        }
        hostedMatches.add(match);
        match.startCountdown();

        return match;
    }

    public static boolean isEligibleSchematic(KitType kit, ArenaSchematic schematic, long size) {
        return schematic.isEnabled() && canUseSchematic(kit, schematic)
                && (kit.equals(KitType.teamFight) == schematic.isTeamFightsOnly())
                && (size < 0 || (size >= schematic.getMinPlayerCount() && size <= schematic.getMaxPlayerCount()));
    }

    public static boolean canAllocateSchematic(KitType kit, ArenaSchematic schematic, long size,
            boolean ranked, Set<String> range) {
        return isEligibleSchematic(kit, schematic, size)
                && (range == null || range.contains(schematic.getName()))
                && (!ranked || schematic.isSupportsRanked());
    }

    public static boolean canUseSchematic(KitType kitType, ArenaSchematic schematic) {
        if (schematic.isEventBound()) return false;
        String kitId = kitType.getId();

        if (kitType.isBedFight()) return schematic.isBedFightOnly();
        if (kitType.isTopFight()) return schematic.isTopFightOnly();
        if (kitType.isFireballFight()) return schematic.isFireballFightOnly();
        if (kitType.isBlockFight()) return schematic.isBlockFightOnly();
        if (kitType.isEmeraldRush()) return schematic.isEmeraldRushOnly();
        if (kitType.isSkyWars()) return schematic.isSkyWarsOnly();
        if (kitType.isFinalUhc()) return schematic.isFinalUhcOnly();
        if (kitId.equals("CAVEUHC")) return schematic.isCaveUHCOnly();
        if (kitId.equals("BUILDUHC")) return schematic.isBuildUHCOnly();
        if (kitId.equals("SPLEEF")) return schematic.isSpleefOnly();
        if (kitId.equals("SUMO")) return schematic.isSumoOnly();
        if (BoxingRules.isBoxingKit(kitType)) return schematic.isBoxingOnly();
        if (kitId.equals("HCF")) return schematic.isHCFOnly();
        if (kitType.equals(KitType.teamFight)) return schematic.isTeamFightsOnly();

        if (schematic.isCaveUHCOnly()) return kitId.equals("CAVEUHC");
        if (schematic.isBuildUHCOnly()) return kitId.equals("BUILDUHC");
        if (schematic.isSpleefOnly()) return kitId.equals("SPLEEF");
        if (schematic.isSumoOnly()) return kitId.equals("SUMO");
        if (schematic.isBoxingOnly()) return BoxingRules.isBoxingKit(kitType);
        if (schematic.isHCFOnly()) return kitId.equals("HCF");
        if (schematic.isBedFightOnly()) return kitType.isBedFight();
        if (schematic.isTopFightOnly()) return kitType.isTopFight();
        if (schematic.isFireballFightOnly()) return kitType.isFireballFight();
        if (schematic.isBlockFightOnly()) return kitType.isBlockFight();
        if (schematic.isEmeraldRushOnly()) return kitType.isEmeraldRush();
        if (schematic.isSkyWarsOnly()) return kitType.isSkyWars();
        if (schematic.isFinalUhcOnly()) return kitType.isFinalUhc();

        return true;
    }

    private static List<org.bukkit.Location> resolveFfaSpawns(KitType kitType, Arena arena, int teamCount) {
        if (kitType.isSkyWars() && arena.getEventSpawns() != null && arena.getEventSpawns().size() >= teamCount) {
            List<org.bukkit.Location> islandSpawns = new java.util.ArrayList<>(arena.getEventSpawns());
            Collections.shuffle(islandSpawns);
            return islandSpawns.subList(0, teamCount);
        }
        return PartyFfaSpawns.resolve(arena.getSpectatorSpawn(), teamCount);
    }

    void removeMatch(Match match) {
        hostedMatches.remove(match);
    }

    /**
     * Gets a read-only set containing all matches currently being hosted.
     * This includes matches that are pre-start and ending.
     * @return a read-only representation of all hosted matches
     */
    public Set<Match> getHostedMatches() {
        return ImmutableSet.copyOf(hostedMatches);
    }

    /**
     * Returns a sum of all players who are playing in an IN_PROGRESS match
     * @return number of players playing in IN_PROGRESS matches
     */
    public int countPlayersPlayingInProgressMatches() {
        return countPlayersPlayingMatches(m -> m.getState() == MatchState.COUNTDOWN || m.getState() == MatchState.IN_PROGRESS);
    }

    /**
     * Returns a sum of all players who are playing in a {@link Match}
     * that passes the {@link Predicate} provided.
     * @return number of players playing in matches that
     *          pass the {@link Predicate} provided
     */
    public int countPlayersPlayingMatches(Predicate<Match> inclusionPredicate) {
        int result = 0;

        for (Match match : hostedMatches) {
            if (inclusionPredicate.test(match)) {
                for (MatchTeam team : match.getTeams()) {
                    result += team.getAliveMembers().size();
                }
            }
        }

        return result;
    }

    public int countPlayersPlayingQueueMatches(KitType kit, boolean ranked, boolean party,
            eu.bcz.micetpvp.nomisplace.KbSelection selection) {
        MatchKind kind = party ? MatchKind.PARTY_QUEUE : MatchKind.SOLO_QUEUE;
        return countPlayersPlayingMatches(match -> match.getKitType() == kit
                && match.isRanked() == ranked && match.getContext().getKind() == kind
                && java.util.Objects.equals(selection, match.getContext().getKbSelection())
                && (match.getState() == MatchState.COUNTDOWN || match.getState() == MatchState.IN_PROGRESS));
    }

    public int countPlayersPlayingBuildUhcQueueMatches(KitType kit, boolean ranked, boolean party,
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        MatchKind kind = party ? MatchKind.PARTY_QUEUE : MatchKind.SOLO_QUEUE;
        return countPlayersPlayingMatches(match -> match.getKitType() == kit
                && match.isRanked() == ranked && match.getContext().getKind() == kind
                && match.getContext().getBuildUhcMode() == mode
                && (match.getState() == MatchState.COUNTDOWN || match.getState() == MatchState.IN_PROGRESS));
    }

    /**
     * Gets the match currently being played by the player provided.
     * In this context, played means a player who alive and fighting on a team
     *
     * @param player player to look up match for
     * @return the match being played by the provided player
     */
    public Match getMatchPlaying(Player player) {
        return playingMatchCache.get(player.getUniqueId());
    }

    /**
     * Gets the match currently being spectated by the player provided.
     * In this context, spectated includes both players who died while
     * fighting who have not left and players who joined via /spectate.
     *
     * @param player player to look up match for
     * @return the match being spectated by the provided player
     */
    public Match getMatchSpectating(Player player) {
        return spectatingMatchCache.get(player.getUniqueId());
    }

    /**
     * Gets the match currently being spectated or played by the player provided.
     * This method acts as a combination of {@link MatchHandler#getMatchPlaying(Player)}
     * and {@link MatchHandler#getMatchSpectating(Player)}.
     *
     * @param player player to look up match for
     * @return the match being played or spectated by the provided player
     */
    public Match getMatchPlayingOrSpectating(Player player) {
        Match playing = playingMatchCache.get(player.getUniqueId());

        if (playing != null) {
            return playing;
        } else {
            return spectatingMatchCache.get(player.getUniqueId());
        }
    }

    /**
     * Checks if the player specified is playing a match.
     * See {@link MatchHandler#getMatchPlaying(Player)} for a definition
     * of the term playing.
     * @param player player to look up match for
     * @return if a match is being played by the provided player
     */
    public boolean isPlayingMatch(Player player) {
        return playingMatchCache.containsKey(player.getUniqueId());
    }

    /**
     * Checks if the player specified is spectating a match.
     * See {@link MatchHandler#getMatchSpectating(Player)} (UUID)} for a
     * definition of the term spectating.
     * @param player player to look up match for
     * @return if a match is being spectated by the provided player
     */
    public boolean isSpectatingMatch(Player player) {
        return spectatingMatchCache.containsKey(player.getUniqueId());
    }

    /**
     * Checks if the player specified is playing or spectating a match.
     * See {@link MatchHandler#getMatchPlayingOrSpectating(Player)} for a definition
     * of the term playing or spectating.
     * @param player player to look up match for
     * @return if a match is being played or spectated by the provided player
     */
    public boolean isPlayingOrSpectatingMatch(Player player) {
        if (player == null) return false;
        return playingMatchCache.containsKey(player.getUniqueId()) || spectatingMatchCache.containsKey(player.getUniqueId());
    }

}
