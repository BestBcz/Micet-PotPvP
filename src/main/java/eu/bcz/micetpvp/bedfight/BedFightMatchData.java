package eu.bcz.micetpvp.bedfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.bcz.micetpvp.match.listener.MatchDeathMessageListener;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.bcz.micetpvp.util.VisibilityUtils;
import eu.revils.revilspvp.kt.util.Cuboid;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Runtime-only state for a BedFight match. Team 1 is always blue and team 2 is
 * always red, which keeps the assignment stable for future 2v2 matches too.
 */
public final class BedFightMatchData {

    public static final int RESPAWN_DELAY_TICKS = 60;
    public static final int VOID_DISTANCE_BELOW_SPAWN = 15;
    public static final int MAX_BUILD_HEIGHT_ABOVE_SPAWN = 8;
    public static final int SPAWN_PROTECTION_TICKS = 30;

    private static final int BED_DEFENCE_HORIZONTAL_RADIUS = 3;
    private static final int BED_DEFENCE_VERTICAL_RADIUS = 3;

    private final Match match;
    private final Map<MatchTeam, Location> teamSpawns = new IdentityHashMap<>();
    private final Map<MatchTeam, Boolean> bedsAlive = new IdentityHashMap<>();
    private final Map<MatchTeam, Set<BlockVector>> bedBlocks = new IdentityHashMap<>();
    private final Map<BlockVector, MatchTeam> bedOwners = new HashMap<>();
    private final Set<BlockVector> originalDefenceBlocks = new HashSet<>();
    private final Map<UUID, Kit> respawnKits = new HashMap<>();
    private final Set<UUID> respawning = new HashSet<>();
    private final Map<UUID, Integer> respawnDeadlines = new HashMap<>();
    private final Map<UUID, Integer> spawnProtectionDeadlines = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, EntityDamageEvent> pendingDeathDamageEvents = new HashMap<>();
    private final Map<UUID, Vector> pendingDeathVelocities = new HashMap<>();

    public BedFightMatchData(Match match) {
        this.match = match;
        for (MatchTeam team : match.getTeams()) {
            teamSpawns.put(team, match.getSpawnLocation(team));
        }
        scanBeds();
    }

    public boolean isBedAlive(MatchTeam team) {
        return team != null && Boolean.TRUE.equals(bedsAlive.get(team));
    }

    public MatchTeam getBedOwner(Block block) {
        return bedOwners.get(vectorOf(block));
    }

    public Set<BlockVector> getNavigationCandidates() {
        Set<BlockVector> result = new HashSet<>(originalDefenceBlocks);
        result.addAll(bedOwners.keySet());
        return result;
    }

    public boolean isBedOrOriginalDefence(Block block) {
        BlockVector vector = vectorOf(block);
        return bedOwners.containsKey(vector) || originalDefenceBlocks.contains(vector);
    }

    public boolean isRespawning(Player player) {
        return player != null && isRespawning(player.getUniqueId());
    }

    public boolean isRespawning(UUID playerUuid) {
        return playerUuid != null && respawning != null && respawning.contains(playerUuid);
    }

    public void handlePlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        clearSpawnProtection(player);
        respawning.remove(uuid);
        respawnDeadlines.remove(uuid);
        pendingDeathDamageEvents.remove(uuid);
        pendingDeathVelocities.remove(uuid);
    }

    public Set<BlockVector> getBedBlocks(MatchTeam team) {
        Set<BlockVector> blocks = bedBlocks.get(team);
        if (blocks == null) return java.util.Collections.emptySet();
        Set<BlockVector> result = new HashSet<>();
        for (BlockVector block : blocks) result.add(new BlockVector(block.getBlockX(), block.getBlockY(), block.getBlockZ()));
        return java.util.Collections.unmodifiableSet(result);
    }

    public int getRemainingRespawnTicks(Player player) {
        return getRemainingRespawnTicks(player.getUniqueId());
    }

    public int getRemainingRespawnTicks(UUID playerUuid) {
        if (!respawning.contains(playerUuid)) return 0;
        Integer deadline = respawnDeadlines.get(playerUuid);
        return deadline == null ? RESPAWN_DELAY_TICKS : Math.max(0, Math.min(RESPAWN_DELAY_TICKS,
                deadline - eu.bcz.micetpvp.Micet.botduel.BotNavigationTask.getServerTick()));
    }

    public boolean isSpawnProtected(Player player) {
        UUID uuid = player.getUniqueId();
        Integer deadline = spawnProtectionDeadlines.get(uuid);
        if (deadline == null) return false;
        if (deadline - eu.bcz.micetpvp.Micet.botduel.BotNavigationTask.getServerTick() > 0) return true;
        spawnProtectionDeadlines.remove(uuid);
        return false;
    }

    void protectSpawn(Player player) {
        spawnProtectionDeadlines.put(player.getUniqueId(),
                eu.bcz.micetpvp.Micet.botduel.BotNavigationTask.getServerTick() + SPAWN_PROTECTION_TICKS);
    }

    public void clearSpawnProtection(Player player) {
        spawnProtectionDeadlines.remove(player.getUniqueId());
    }

    /**
     * Keeps the two-block-tall respawn space and the blocks immediately around
     * it clear. Protecting every team's spawn prevents either side from sealing
     * an opponent into their respawn point.
     */
    public boolean isSpawnBuildProtected(Block block) {
        for (Location spawn : teamSpawns.values()) {
            if (spawn.getWorld() != block.getWorld()) {
                continue;
            }

            int relativeY = block.getY() - spawn.getBlockY();
            if (relativeY >= 0 && relativeY <= 1
                    && Math.abs(block.getX() - spawn.getBlockX()) <= 1
                    && Math.abs(block.getZ() - spawn.getBlockZ()) <= 1) {
                return true;
            }
        }

        return false;
    }

    public int getKills(UUID playerUuid) {
        return kills.getOrDefault(playerUuid, 0);
    }

    public boolean isFinalDeath(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return team != null && !isBedAlive(team);
    }

    public int getMaxBuildY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() + MAX_BUILD_HEIGHT_ABOVE_SPAWN;
    }

    public int getVoidY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() - VOID_DISTANCE_BELOW_SPAWN;
    }

    public void setRespawnKit(Player player, Kit kit) {
        if (kit == null) {
            respawnKits.remove(player.getUniqueId());
        } else {
            respawnKits.put(player.getUniqueId(), kit);
        }
    }

    public void preparePlayersAtStart() {
        for (MatchTeam team : match.getTeams()) {
            for (UUID playerUuid : team.getAliveMembers()) {
                Player player = Bukkit.getPlayer(playerUuid);
                if (player == null || !player.isOnline()) {
                    continue;
                }

                Kit selected = respawnKits.get(playerUuid);
                if (selected == null) {
                    selected = Kit.ofDefaultKit(match.getKitType());
                    respawnKits.put(playerUuid, selected);
                    selected.apply(player);
                }

                applyTeamColors(player);
            }
        }
    }

    public void applyTeamColors(Player player) {
        TeamKitColorUtils.applyWoolAndLeatherColors(match, player);
    }

    public void handleDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (isRespawning(player)) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
            return;
        }
        MatchTeam team = match.getTeam(player.getUniqueId());

        PlayerUtils.animateDeath(player, true);
        recordKill(player, resolveKiller(player, player.getKiller()));

        if (team == null || !isBedAlive(team)) {
            match.markDead(player);
            match.addSpectator(player, null, true);
            match.teleportAfterDeath(player, match.isVoidFall(player, getVoidY(player)));
            return;
        }

        // The inventory is cleared explicitly by enterRespawnState. Keeping it
        // here only prevents the server from materialising its precomputed
        // death drops (notably the wooden sword) after this event returns.
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setDroppedExp(0);

        beginRespawn(player);
    }

    /**
     * BedFight deaths while a bed is alive deliberately avoid PlayerDeathEvent.
     * This keeps the existing instant spectator transition and avoids the death
     * screen/client respawn terrain reload.
     */
    public void handleNonFinalDeath(Player player, Player suggestedKiller) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null || !isBedAlive(team) || !respawning.add(player.getUniqueId())) {
            return;
        }

        Player killer = resolveKiller(player, suggestedKiller);
        recordKill(player, killer);
        MatchDeathMessageListener.broadcast(match, player, killer, false);
        PlayerUtils.animateDeath(player, true);
        enterRespawnState(player);
    }

    /**
     * Converts a lethal BedFight hit into a harmless hit for the real player,
     * while retaining its NMS-computed velocity for the fake corpse.
     */
    public boolean prepareNonFinalDeath(Player player, Player suggestedKiller, EntityDamageEvent damageEvent) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        UUID playerUuid = player.getUniqueId();
        if (team == null || !isBedAlive(team) || !respawning.add(playerUuid)) {
            return false;
        }

        Player killer = resolveKiller(player, suggestedKiller);
        recordKill(player, killer);
        MatchDeathMessageListener.broadcast(match, player, killer, false);
        pendingDeathDamageEvents.put(playerUuid, damageEvent);

        // PlayerVelocityEvent is emitted before this task. Environmental hits
        // that do not emit it still complete with the player's current motion.
        Bukkit.getScheduler().runTask(MicetPvP.getInstance(),
                () -> finishPendingNonFinalDeath(player));
        return true;
    }

    public void capturePendingDeathVelocity(Player player, Vector velocity) {
        UUID playerUuid = player.getUniqueId();
        if (pendingDeathDamageEvents.containsKey(playerUuid)) {
            pendingDeathVelocities.put(playerUuid, velocity.clone());
        }
    }

    private void finishPendingNonFinalDeath(Player player) {
        UUID playerUuid = player.getUniqueId();
        EntityDamageEvent damageEvent = pendingDeathDamageEvents.remove(playerUuid);
        Vector lethalVelocity = pendingDeathVelocities.remove(playerUuid);
        if (damageEvent == null) {
            return;
        }

        if (!player.isOnline() || match.getState() != MatchState.IN_PROGRESS) {
            respawning.remove(playerUuid);
            return;
        }

        PlayerUtils.animateDeath(player, true, damageEvent, lethalVelocity);
        enterRespawnState(player);
    }

    private void beginRespawn(Player player) {
        if (!respawning.add(player.getUniqueId())) {
            return;
        }

        enterRespawnState(player);
    }

    private void enterRespawnState(Player player) {
        clearSpawnProtection(player);
        respawnDeadlines.put(player.getUniqueId(),
                eu.bcz.micetpvp.Micet.botduel.BotNavigationTask.getServerTick() + RESPAWN_DELAY_TICKS);
        match.getLastDamagers().remove(player.getUniqueId());
        // This is the source-level inventory policy for non-final BedFight
        // deaths: delete the inventory, never turn it into world drops.
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.updateInventory();

        match.addSpectator(player, null, true);
        match.teleportAfterDeath(player, match.isVoidFall(player, getVoidY(player)));
        player.setAllowFlight(true);
        player.setFlying(true);
        player.sendMessage(ChatColor.WHITE + "You will respawn in 3 seconds.");

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> respawn(player), RESPAWN_DELAY_TICKS);
    }

    public void destroyBed(Player breaker, MatchTeam owner) {
        if (owner == null || !isBedAlive(owner)) {
            return;
        }

        bedsAlive.put(owner, false);
        match.navigationChanged();
        Set<BlockVector> blocks = bedBlocks.get(owner);
        if (blocks != null) {
            World world = match.getArena().getBounds().getWorld();
            for (BlockVector vector : blocks) {
                // Suppress physics while clearing each half. Otherwise removing
                // the first half can make the other half break naturally and
                // drop a bed item before we reach it.
                world.getBlockAt(vector.getBlockX(), vector.getBlockY(), vector.getBlockZ())
                        .setTypeId(Material.AIR.getId(), false);
            }
        }

        String ownerName = getTeamDisplayName(owner);
        match.messageAll(ownerName + ChatColor.RED + "'s bed was destroyed by "
                + getTeamChatColor(match.getPreviousTeam(breaker.getUniqueId())) + breaker.getName()
            );

        Set<UUID> notified = new HashSet<>();
        for (MatchTeam team : match.getTeams()) {
            notified.addAll(team.getAllMembers());
        }
        for (UUID playerUuid : notified) {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null && player.isOnline()) {
                player.playSound(player.getEyeLocation(), Sound.ENDERDRAGON_GROWL, 10F, 1F);
            }
        }
    }

    public String getTeamDisplayName(MatchTeam team) {
        return getTeamChatColor(team) + (match.getTeams().get(0) == team ? "Blue Team" : "Red Team");
    }

    public ChatColor getTeamChatColor(MatchTeam team) {
        return match.getTeams().get(0) == team ? ChatColor.BLUE : ChatColor.RED;
    }

    public void clear() {
        respawning.clear();
        respawnDeadlines.clear();
        spawnProtectionDeadlines.clear();
        respawnKits.clear();
        kills.clear();
        pendingDeathDamageEvents.clear();
        pendingDeathVelocities.clear();
    }

    private void respawn(Player player) {
        respawning.remove(player.getUniqueId());
        respawnDeadlines.remove(player.getUniqueId());

        if (!player.isOnline() || match.getState() != MatchState.IN_PROGRESS) {
            return;
        }

        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null) {
            return;
        }

        match.removeSpectator(player, false, false);
        PatchedPlayerUtils.resetInventory(player, GameMode.SURVIVAL);
        player.teleport(getTeamSpawn(team));

        Kit kit = respawnKits.get(player.getUniqueId());
        if (kit == null) {
            kit = Kit.ofDefaultKit(match.getKitType());
            respawnKits.put(player.getUniqueId(), kit);
        }
        kit.apply(player);
        applyTeamColors(player);

        player.setAllowFlight(false);
        player.setFlying(false);
        VisibilityUtils.updateVisibility(player);
        repairRespawnPosition(player);
        player.sendMessage(ChatColor.AQUA + "You have respawned!");

        protectSpawn(player);
    }

    private void repairRespawnPosition(Player player) {
        EntitySyncUtils.repairMatchTarget(match, player);

        // Repeat after the tracker has processed the game-mode, visibility and
        // teleport changes from this tick. This prevents a stale spectator
        // coordinate from becoming the base of subsequent relative movement.
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (player.isOnline() && match.getState() == MatchState.IN_PROGRESS && !isRespawning(player)) {
                EntitySyncUtils.repairMatchTarget(match, player);
            }
        }, 2L);
    }

    public Player resolveKiller(Player victim, Player suggestedKiller) {
        if (isOpponent(victim, suggestedKiller)) {
            return suggestedKiller;
        }

        UUID lastDamagerUuid = match.getLastDamagers().get(victim.getUniqueId());
        Player lastDamager = lastDamagerUuid == null ? null : Bukkit.getPlayer(lastDamagerUuid);
        return isOpponent(victim, lastDamager) ? lastDamager : null;
    }

    private boolean isOpponent(Player victim, Player candidate) {
        if (candidate == null || candidate.equals(victim)) {
            return false;
        }

        MatchTeam victimTeam = match.getPreviousTeam(victim.getUniqueId());
        MatchTeam candidateTeam = match.getPreviousTeam(candidate.getUniqueId());
        return victimTeam != null && candidateTeam != null && victimTeam != candidateTeam;
    }

    private void recordKill(Player victim, Player killer) {
        if (isOpponent(victim, killer)) {
            UUID killerUuid = killer.getUniqueId();
            kills.put(killerUuid, kills.getOrDefault(killerUuid, 0) + 1);
        }
    }

    private void scanBeds() {
        List<Block> candidates = new ArrayList<>();
        Cuboid bounds = match.getArena().getBounds();
        World world = bounds.getWorld();

        for (int x = bounds.getLowerX(); x <= bounds.getUpperX(); x++) {
            for (int y = bounds.getLowerY(); y <= bounds.getUpperY(); y++) {
                for (int z = bounds.getLowerZ(); z <= bounds.getUpperZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (block.getType() == Material.BED_BLOCK) {
                        candidates.add(block);
                    }
                }
            }
        }

        Set<BlockVector> claimed = new HashSet<>();
        for (MatchTeam team : match.getTeams()) {
            Block nearest = findNearestUnclaimedBed(candidates, claimed, getTeamSpawn(team));
            Set<BlockVector> wholeBed = new HashSet<>();

            if (nearest != null) {
                addBedBlockAndOtherHalf(nearest, wholeBed);
                claimed.addAll(wholeBed);
            }

            bedBlocks.put(team, wholeBed);
            bedsAlive.put(team, !wholeBed.isEmpty());
            for (BlockVector vector : wholeBed) {
                bedOwners.put(vector, team);
            }

            if (wholeBed.isEmpty()) {
                String teamName = match.getTeams().get(0) == team ? "Blue Team" : "Red Team";
                MicetPvP.getInstance().getLogger().warning("No bed was found for " + teamName
                        + " in BedFight arena " + match.getArena().getSchematic()
                        + " #" + match.getArena().getCopy() + ". That team will not be able to respawn.");
            } else {
                recordOriginalDefence(wholeBed);
            }
        }
    }

    private Block findNearestUnclaimedBed(List<Block> candidates, Set<BlockVector> claimed, Location spawn) {
        Block nearest = null;
        double nearestDistance = Double.MAX_VALUE;

        for (Block candidate : candidates) {
            if (claimed.contains(vectorOf(candidate))) {
                continue;
            }

            double distance = candidate.getLocation().toVector().distanceSquared(spawn.toVector());
            if (distance < nearestDistance) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }

        return nearest;
    }

    private void addBedBlockAndOtherHalf(Block block, Set<BlockVector> target) {
        target.add(vectorOf(block));

        BlockFace[] faces = { BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST };
        for (BlockFace face : faces) {
            Block relative = block.getRelative(face);
            if (relative.getType() == Material.BED_BLOCK) {
                target.add(vectorOf(relative));
            }
        }
    }

    private void recordOriginalDefence(Set<BlockVector> bed) {
        World world = match.getArena().getBounds().getWorld();

        for (BlockVector bedVector : bed) {
            for (int x = -BED_DEFENCE_HORIZONTAL_RADIUS; x <= BED_DEFENCE_HORIZONTAL_RADIUS; x++) {
                for (int y = -BED_DEFENCE_VERTICAL_RADIUS; y <= BED_DEFENCE_VERTICAL_RADIUS; y++) {
                    for (int z = -BED_DEFENCE_HORIZONTAL_RADIUS; z <= BED_DEFENCE_HORIZONTAL_RADIUS; z++) {
                        Block block = world.getBlockAt(
                                bedVector.getBlockX() + x,
                                bedVector.getBlockY() + y,
                                bedVector.getBlockZ() + z);
                        if (block.getType() == Material.WOOD || block.getType() == Material.ENDER_STONE) {
                            originalDefenceBlocks.add(vectorOf(block));
                        }
                    }
                }
            }
        }
    }

    private Location getTeamSpawn(MatchTeam team) {
        Location spawn = teamSpawns.get(team);
        if (spawn == null) {
            spawn = teamSpawns.get(match.getTeams().get(0));
        }
        return spawn.clone();
    }

    private BlockVector vectorOf(Block block) {
        return new BlockVector(block.getX(), block.getY(), block.getZ());
    }
}
