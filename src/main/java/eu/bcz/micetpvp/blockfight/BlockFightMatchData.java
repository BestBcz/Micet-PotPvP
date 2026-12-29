package eu.bcz.micetpvp.blockfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotNavigationTask;
import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchEndReason;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import eu.bcz.micetpvp.util.LegacyFeedback;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runtime state for Minemen Club-style Block Fight (refactored Placement mode).
 * Supports 1v1, 2v2, Party Split, and multi-team Party FFA.
 */
public final class BlockFightMatchData {

    private static final int VOID_REENTRY_COOLDOWN_TICKS = 6;
    private static final long WEAPON_WARNING_COOLDOWN_MS = 1500L;

    private final Match match;
    private final Map<MatchTeam, Location> teamSpawns = new IdentityHashMap<>();
    private final Map<MatchTeam, Integer> teamHits = new IdentityHashMap<>();
    private final Map<UUID, Kit> selectedKits = new HashMap<>();
    private final Map<UUID, Integer> spawnProtectionDeadlines = new HashMap<>();
    private final Map<UUID, Integer> voidRespawnGuards = new HashMap<>();
    private final Map<String, Long> hitCooldowns = new HashMap<>();
    private final Map<UUID, Long> weaponWarningAt = new HashMap<>();
    private final List<BukkitTask> scheduledTasks = new ArrayList<>();

    public BlockFightMatchData(Match match) {
        this.match = match;
        for (MatchTeam team : match.getTeams()) {
            teamSpawns.put(team, match.getSpawnLocation(team));
            teamHits.put(team, 0);
        }
    }

    public static boolean isScoringWeapon(ItemStack item) {
        if (item == null || item.getType() == null) {
            return false;
        }
        String name = item.getType().name();
        return name.endsWith("_SWORD") || name.endsWith("_AXE");
    }

    public boolean checkWeaponOrWarn(Player attacker) {
        if (attacker == null) {
            return false;
        }
        if (isScoringWeapon(attacker.getItemInHand())) {
            return true;
        }
        long now = System.currentTimeMillis();
        Long last = weaponWarningAt.get(attacker.getUniqueId());
        if (last == null || (now - last) >= WEAPON_WARNING_COOLDOWN_MS) {
            weaponWarningAt.put(attacker.getUniqueId(), now);
            attacker.sendMessage(ChatColor.RED + "You must be holding a weapon to score hits.");
        }
        return false;
    }

    public int getHitLimit() {
        return ModeConfig.blockFightHitLimit();
    }

    public int getVoidPenaltyHits() {
        return ModeConfig.blockFightVoidPenaltyHits();
    }

    public int getTeamHits(MatchTeam team) {
        return team == null ? 0 : teamHits.getOrDefault(team, 0);
    }

    public int getHighestOpponentHits(MatchTeam targetTeam) {
        int highest = 0;
        for (MatchTeam team : match.getTeams()) {
            if (team == targetTeam) {
                continue;
            }
            highest = Math.max(highest, getTeamHits(team));
        }
        return highest;
    }

    public int getHitsRemaining(UUID targetUuid) {
        MatchTeam targetTeam = match.getTeam(targetUuid);
        if (targetTeam == null) {
            targetTeam = match.getPreviousTeam(targetUuid);
        }
        if (targetTeam == null) {
            return getHitLimit();
        }
        return Math.max(0, getHitLimit() - getHighestOpponentHits(targetTeam));
    }

    public MatchTeam getLeadingTeam() {
        MatchTeam leader = null;
        int best = -1;
        for (MatchTeam team : match.getTeams()) {
            int hits = getTeamHits(team);
            if (hits > best) {
                best = hits;
                leader = team;
            }
        }
        return leader;
    }

    public boolean isHitOnCooldown(UUID attacker, UUID victim, long nowMillis) {
        int cooldownMs = ModeConfig.blockFightHitCooldownMillis();
        if (cooldownMs <= 0) {
            return false;
        }
        String key = attacker + ":" + victim;
        Long last = hitCooldowns.get(key);
        if (last != null && (nowMillis - last) < cooldownMs) {
            return true;
        }
        hitCooldowns.put(key, nowMillis);
        return false;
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
        int ticks = ModeConfig.blockFightSpawnProtectionTicks();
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

    public void handlePlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        spawnProtectionDeadlines.remove(uuid);
        voidRespawnGuards.remove(uuid);
        weaponWarningAt.remove(uuid);
    }

    public boolean isSpawnBuildProtected(Block block) {
        for (Location spawn : teamSpawns.values()) {
            if (spawn == null || spawn.getWorld() != block.getWorld()) {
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

    public int getMaxBuildY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() + ModeConfig.blockFightMaxBuildHeight();
    }

    public int getVoidY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() - ModeConfig.blockFightVoidDistance();
    }

    public void setSelectedKit(Player player, Kit kit) {
        if (kit == null) {
            selectedKits.remove(player.getUniqueId());
        } else {
            selectedKits.put(player.getUniqueId(), kit);
        }
    }

    public void preparePlayersAtStart() {
        for (MatchTeam team : match.getTeams()) {
            for (UUID playerUuid : team.getAliveMembers()) {
                Player player = Bukkit.getPlayer(playerUuid);
                if (player == null || !player.isOnline()) {
                    continue;
                }
                Kit selected = selectedKits.get(playerUuid);
                if (selected == null) {
                    selected = Kit.ofDefaultKit(match.getKitType());
                    selectedKits.put(playerUuid, selected);
                    selected.apply(player);
                }
                applyTeamColors(player);
            }
        }
        syncExperienceBars();
    }

    public void syncExperienceBars() {
        if (Bukkit.getServer() == null) {
            return;
        }
        for (MatchTeam team : match.getTeams()) {
            for (UUID playerUuid : team.getAliveMembers()) {
                Player player = Bukkit.getPlayer(playerUuid);
                if (player != null && player.isOnline()) {
                    player.setLevel(getHitsRemaining(playerUuid));
                    player.setExp(0.0F);
                }
            }
        }
    }

    public void applyTeamColors(Player player) {
        TeamKitColorUtils.applyWoolAndLeatherColors(match, player);
    }

    /**
     * Adds hits to {@code scorerTeam} and returns {@code true} if the team has
     * reached the configured hit limit.
     */
    boolean addTeamHits(MatchTeam scorerTeam, int amount) {
        if (scorerTeam == null || amount <= 0) {
            return false;
        }
        int updated = teamHits.getOrDefault(scorerTeam, 0) + amount;
        teamHits.put(scorerTeam, updated);
        return updated >= getHitLimit();
    }

    /**
     * Resolves which opposing team(s) receive the +10 void penalty hits.
     * - 2-team matches: always awards the single opposing team (even on self-void).
     * - 3+ team Party FFA: awards the last damager's alive team if present; otherwise
     *   awards all other alive teams to prevent self-void griefing.
     */
    List<MatchTeam> resolveVoidScorers(MatchTeam victimTeam, UUID lastDamagerUuid) {
        if (victimTeam == null) {
            return Collections.emptyList();
        }
        List<MatchTeam> otherAliveTeams = new ArrayList<>();
        for (MatchTeam team : match.getTeams()) {
            if (team != victimTeam && !team.getAliveMembers().isEmpty()) {
                otherAliveTeams.add(team);
            }
        }
        if (otherAliveTeams.isEmpty()) {
            return Collections.emptyList();
        }
        if (otherAliveTeams.size() == 1) {
            return otherAliveTeams;
        }

        if (lastDamagerUuid != null) {
            MatchTeam damagerTeam = match.getTeam(lastDamagerUuid);
            if (damagerTeam != null && damagerTeam != victimTeam && !damagerTeam.getAliveMembers().isEmpty()) {
                return Collections.singletonList(damagerTeam);
            }
        }
        return otherAliveTeams;
    }

    public boolean recordValidHit(Player attacker, Player victim) {
        if (match.getState() != MatchState.IN_PROGRESS) {
            return false;
        }
        MatchTeam attackerTeam = match.getTeam(attacker.getUniqueId());
        MatchTeam victimTeam = match.getTeam(victim.getUniqueId());
        if (attackerTeam == null || victimTeam == null || attackerTeam == victimTeam) {
            return false;
        }

        boolean won = addTeamHits(attackerTeam, 1);
        syncExperienceBars();
        if (won) {
            LegacyFeedback.playOrb(attacker);
            eliminateLosingTeams(attackerTeam, victim, attacker.getUniqueId());
        }
        return won;
    }

    public void handleDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setDroppedExp(0);

        PlayerUtils.animateDeath(player, true);
        match.markDead(player);
        clearLoserInventory(player);
        match.addSpectator(player, null, true);

        match.teleportAfterDeath(player, match.isVoidFall(player, getVoidY(player)));
    }

    private static void clearLoserInventory(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.updateInventory();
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

    /**
     * Routes all losing team members through the standard player death/defeat
     * path (death event, kill effect, death message, markDead, spectator switch,
     * and inventory clear) just like Boxing/BedFight/FireballFight.
     */
    void eliminateLosingTeams(MatchTeam winningTeam, Player primaryVictim, UUID killerUuid) {
        if (winningTeam == null || match.getState() != MatchState.IN_PROGRESS) {
            return;
        }

        List<UUID> losers = new ArrayList<>();
        UUID primaryId = primaryVictim != null ? primaryVictim.getUniqueId() : null;
        if (primaryId != null) {
            MatchTeam primaryTeam = match.getTeam(primaryId);
            if (primaryTeam != null && primaryTeam != winningTeam && primaryTeam.isAlive(primaryId)) {
                losers.add(primaryId);
            }
        }
        for (MatchTeam team : match.getTeams()) {
            if (team == winningTeam) {
                continue;
            }
            for (UUID memberUuid : new ArrayList<>(team.getAliveMembers())) {
                if (!losers.contains(memberUuid)) {
                    losers.add(memberUuid);
                }
            }
        }

        for (UUID loserUuid : losers) {
            MatchTeam loserTeam = match.getTeam(loserUuid);
            if (loserTeam == null || !loserTeam.isAlive(loserUuid)) {
                continue;
            }
            if (killerUuid != null && winningTeam.getAllMembers().contains(killerUuid)) {
                match.getLastDamagers().put(loserUuid, killerUuid);
            }
            Player loser = Bukkit.getPlayer(loserUuid);
            if (loser != null && loser.isOnline() && !match.isSpectator(loserUuid)) {
                match.eliminateOnScore(loser);
                // Fallback if PlayerDeathEvent did not fire (e.g. unit test mocks)
                if (loserTeam.isAlive(loserUuid)) {
                    match.markDead(loser);
                    clearLoserInventory(loser);
                    match.addSpectator(loser, null, true);
                }
            } else {
                match.markOfflineDead(loserUuid);
            }
        }

        if (match.getState() == MatchState.IN_PROGRESS) {
            match.finishWithWinner(winningTeam, MatchEndReason.ENEMIES_ELIMINATED);
        }
    }

    void playVoidScore(MatchTeam winner, Player victim, UUID lastDamager) {
        if (winner == null) {
            match.playSoundAll(Sound.ORB_PICKUP, 1.2F);
            return;
        }

        // The score sound is native to both versions. Send it only once, before elimination.
        victim.playSound(victim.getLocation(), Sound.ORB_PICKUP, 10F, 1.2F);
        Player scorer = lastDamager != null && winner.isAlive(lastDamager) ? Bukkit.getPlayer(lastDamager) : null;
        if (scorer != null) {
            scorer.playSound(scorer.getLocation(), Sound.ORB_PICKUP, 10F, 1.2F);
        } else {
            winner.playSoundAlive(Sound.ORB_PICKUP, 1.2F);
        }
    }

    public void handleVoidFall(Player victim) {
        if (match.getState() != MatchState.IN_PROGRESS) {
            return;
        }
        UUID victimUuid = victim.getUniqueId();
        int nowTick = BotNavigationTask.getServerTick();
        Integer guardUntil = voidRespawnGuards.get(victimUuid);
        if (guardUntil != null && nowTick < guardUntil) {
            return;
        }
        voidRespawnGuards.put(victimUuid, nowTick + VOID_REENTRY_COOLDOWN_TICKS);

        MatchTeam victimTeam = match.getTeam(victimUuid);
        if (victimTeam == null) {
            return;
        }

        UUID lastDamagerUuid = match.getLastDamagers().remove(victimUuid);
        List<MatchTeam> scorers = resolveVoidScorers(victimTeam, lastDamagerUuid);
        int penalty = getVoidPenaltyHits();

        MatchTeam winner = null;
        int bestWinnerHits = -1;

        for (MatchTeam scorer : scorers) {
            boolean reached = addTeamHits(scorer, penalty);
            UUID creditMember = (lastDamagerUuid != null && scorer.getAllMembers().contains(lastDamagerUuid))
                    ? lastDamagerUuid
                    : scorer.getFirstMember();
            if (creditMember != null) {
                match.getTotalHits().merge(creditMember, penalty, Integer::sum);
            }
            if (reached) {
                int total = getTeamHits(scorer);
                if (total > bestWinnerHits) {
                    bestWinnerHits = total;
                    winner = scorer;
                }
            }
        }

        if (scorers.size() == 1) {
            UUID scorerMember = (lastDamagerUuid != null && scorers.get(0).getAllMembers().contains(lastDamagerUuid))
                    ? lastDamagerUuid
                    : scorers.get(0).getFirstMember();
            String scorerName = scorerMember != null
                    ? MicetPvP.getInstance().getUuidCache().name(scorerMember)
                    : "Opponent";
            match.messageAll(ChatColor.AQUA + victim.getName() + ChatColor.GRAY + " fell into the void "
                    + ChatColor.GRAY + "(" + ChatColor.AQUA + "+" + penalty + ChatColor.WHITE + " hits to "
                    + ChatColor.AQUA + scorerName + ChatColor.GRAY + ").");
        } else if (!scorers.isEmpty()) {
            match.messageAll(ChatColor.AQUA + victim.getName() + ChatColor.GRAY + " fell into the void "
                    + ChatColor.GRAY + "(" + ChatColor.AQUA + "+" + penalty + ChatColor.WHITE + " hits"
                    + ChatColor.GRAY + ").");
        }

        playVoidScore(winner, victim, lastDamagerUuid);
        syncExperienceBars();
        eu.bcz.micetpvp.match.listener.MatchHealthDisplayListener.refreshMatch(match);

        if (winner != null) {
            UUID killerUuid = (lastDamagerUuid != null && winner.getAllMembers().contains(lastDamagerUuid))
                    ? lastDamagerUuid
                    : winner.getFirstMember();
            eliminateLosingTeams(winner, victim, killerUuid);
            return;
        }

        instantRespawn(victim, victimTeam);
    }

    private void instantRespawn(Player player, MatchTeam team) {
        Location spawn = getTeamSpawn(team);
        player.setFallDistance(0.0F);
        player.setFireTicks(0);
        player.setVelocity(new Vector(0.0D, 0.0D, 0.0D));
        PatchedPlayerUtils.resetInventory(player, GameMode.SURVIVAL);
        player.teleport(spawn);

        Kit kit = selectedKits.get(player.getUniqueId());
        if (kit == null) {
            kit = Kit.ofDefaultKit(match.getKitType());
            selectedKits.put(player.getUniqueId(), kit);
        }
        kit.apply(player);
        applyTeamColors(player);
        player.setLevel(getHitsRemaining(player.getUniqueId()));
        player.setExp(0.0F);

        protectSpawn(player);
        EntitySyncUtils.repairMatchTarget(match, player);
        BukkitTask task = Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (player.isOnline() && match.getState() == MatchState.IN_PROGRESS) {
                EntitySyncUtils.repairMatchTarget(match, player);
            }
        }, 2L);
        scheduledTasks.add(task);
    }

    public void clear() {
        for (BukkitTask task : scheduledTasks) {
            if (task != null) {
                task.cancel();
            }
        }
        scheduledTasks.clear();
        spawnProtectionDeadlines.clear();
        voidRespawnGuards.clear();
        hitCooldowns.clear();
        weaponWarningAt.clear();
        selectedKits.clear();
    }

    private Location getTeamSpawn(MatchTeam team) {
        Location spawn = teamSpawns.get(team);
        if (spawn == null) {
            spawn = teamSpawns.get(match.getTeams().get(0));
        }
        return spawn.clone();
    }
}
