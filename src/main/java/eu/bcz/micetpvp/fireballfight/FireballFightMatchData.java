package eu.bcz.micetpvp.fireballfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotNavigationTask;
import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.bcz.micetpvp.match.listener.MatchDeathMessageListener;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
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
import org.bukkit.scheduler.BukkitTask;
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
 * Runtime state for a Minemen Club-style Fireball Fight match (2 teams: Blue vs Red).
 */
public final class FireballFightMatchData {

    private static final int BED_DEFENCE_HORIZONTAL_RADIUS = 4;
    private static final int BED_DEFENCE_VERTICAL_RADIUS = 4;

    private final Match match;
    private final Map<MatchTeam, Location> teamSpawns = new IdentityHashMap<>();
    private final Map<MatchTeam, Boolean> bedsAlive = new IdentityHashMap<>();
    private final Map<MatchTeam, Set<BlockVector>> bedBlocks = new IdentityHashMap<>();
    private final Map<BlockVector, MatchTeam> bedOwners = new HashMap<>();
    private final Set<BlockVector> originalDefenceBlocks = new HashSet<>();
    private final Map<UUID, Kit> respawnKits = new HashMap<>();
    private final Set<UUID> respawning = new HashSet<>();
    private final Map<UUID, Integer> spawnProtectionDeadlines = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Long> fireballCooldowns = new HashMap<>();
    private final Map<UUID, EntityDamageEvent> pendingDeathDamageEvents = new HashMap<>();
    private final Map<UUID, Vector> pendingDeathVelocities = new HashMap<>();
    private final List<BukkitTask> scheduledTasks = new ArrayList<>();
    private final MatchHologramHelper holograms = new MatchHologramHelper();

    public FireballFightMatchData(Match match) {
        this.match = match;
        for (MatchTeam team : match.getTeams()) {
            teamSpawns.put(team, match.getSpawnLocation(team));
        }
        scanBeds();
    }

    public MatchHologramHelper getHolograms() {
        return holograms;
    }

    public Map<UUID, Long> getFireballCooldowns() {
        return fireballCooldowns;
    }

    public boolean isBedAlive(MatchTeam team) {
        return team != null && Boolean.TRUE.equals(bedsAlive.get(team));
    }

    public MatchTeam getBedOwner(Block block) {
        return block == null ? null : bedOwners.get(vectorOf(block));
    }

    public boolean isBedOrOriginalDefence(Block block) {
        if (block == null) {
            return false;
        }
        BlockVector vector = vectorOf(block);
        return bedOwners.containsKey(vector) || originalDefenceBlocks.contains(vector);
    }

    /**
     * Fireballs and TNT may destroy player-placed blocks and original bed
     * defences (wood/endstone/wool), but NEVER beds or native island terrain.
     */
    public boolean canExplosionBreak(Block block) {
        if (block == null || block.getType() == Material.BED_BLOCK) {
            return false;
        }
        BlockVector vector = vectorOf(block);
        if (bedOwners.containsKey(vector)) {
            return false;
        }
        return match.isPlacedBlock(block) || originalDefenceBlocks.contains(vector);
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
        pendingDeathDamageEvents.remove(uuid);
        pendingDeathVelocities.remove(uuid);
    }

    public boolean isSpawnProtected(Player player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        Integer deadline = spawnProtectionDeadlines.get(uuid);
        if (deadline == null) {
            return false;
        }
        if (deadline - BotNavigationTask.getServerTick() > 0) {
            return true;
        }
        spawnProtectionDeadlines.remove(uuid);
        return false;
    }

    void protectSpawn(Player player) {
        int ticks = ModeConfig.fireballSpawnProtectionTicks();
        if (ticks <= 0) {
            return;
        }
        spawnProtectionDeadlines.put(player.getUniqueId(), BotNavigationTask.getServerTick() + ticks);
    }

    public void clearSpawnProtection(Player player) {
        if (player != null) {
            spawnProtectionDeadlines.remove(player.getUniqueId());
        }
    }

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
        return getTeamSpawn(team).getBlockY() + ModeConfig.fireballMaxBuildHeight();
    }

    public int getVoidY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() - ModeConfig.fireballVoidDistance();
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
            teleportAfterDeath(player);
            return;
        }

        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setDroppedExp(0);
        beginRespawn(player);
    }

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

        BukkitTask task = Bukkit.getScheduler().runTask(MicetPvP.getInstance(),
                () -> finishPendingNonFinalDeath(player));
        scheduledTasks.add(task);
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
        match.getLastDamagers().remove(player.getUniqueId());

        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.updateInventory();

        match.addSpectator(player, null, true);
        teleportAfterDeath(player);
        player.setAllowFlight(true);
        player.setFlying(true);

        int delayTicks = ModeConfig.fireballRespawnDelayTicks();
        int seconds = Math.max(1, (int) Math.ceil(delayTicks / 20.0D));
        player.sendMessage(ChatColor.WHITE + "You will respawn in " + seconds + (seconds == 1 ? " second." : " seconds."));

        BukkitTask respawnTask = Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(),
                () -> respawn(player), delayTicks);
        scheduledTasks.add(respawnTask);
    }

    private void teleportAfterDeath(Player player) {
        Location loc = player.getLocation();
        boolean inVoid = loc != null
                && (loc.getBlockY() <= getVoidY(player)
                || (match.getArena() != null && match.getArena().getBounds() != null
                && loc.getBlockY() < match.getArena().getBounds().getLowerY()));
        if (inVoid && match.getArena() != null && match.getArena().getSpectatorSpawn() != null) {
            player.teleport(match.getArena().getSpectatorSpawn());
        } else if (loc != null) {
            player.teleport(loc.add(0, 2, 0));
        }
    }

    private void respawn(Player player) {
        respawning.remove(player.getUniqueId());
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
        BukkitTask task = Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (player.isOnline() && match.getState() == MatchState.IN_PROGRESS && !isRespawning(player)) {
                EntitySyncUtils.repairMatchTarget(match, player);
            }
        }, 2L);
        scheduledTasks.add(task);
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
                world.getBlockAt(vector.getBlockX(), vector.getBlockY(), vector.getBlockZ())
                        .setTypeId(Material.AIR.getId(), false);
            }
        }

        String ownerName = getTeamDisplayName(owner);
        match.messageAll(ownerName + ChatColor.RED + "'s bed was destroyed by "
                + getTeamChatColor(match.getPreviousTeam(breaker.getUniqueId())) + breaker.getName());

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

    public void clear() {
        for (BukkitTask task : scheduledTasks) {
            if (task != null) {
                task.cancel();
            }
        }
        scheduledTasks.clear();
        ExplosiveCombatHelper.clearMatch(match);
        holograms.clearAll();
        respawning.clear();
        spawnProtectionDeadlines.clear();
        respawnKits.clear();
        kills.clear();
        fireballCooldowns.clear();
        pendingDeathDamageEvents.clear();
        pendingDeathVelocities.clear();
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
                        + " in FireballFight arena " + match.getArena().getSchematic()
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
                        Material type = block.getType();
                        if (type == Material.WOOD || type == Material.ENDER_STONE
                                || type == Material.WOOL || type == Material.LADDER) {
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

    private static BlockVector vectorOf(Block block) {
        return new BlockVector(block.getX(), block.getY(), block.getZ());
    }
}
