package eu.bcz.micetpvp.skywars;

import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Runtime state for Pure Minemen Club Practice SkyWars (no chests, no cages;
 * supports 1v1, 2v2, Party Split, and Party FFA).
 */
public final class SkyWarsMatchData {

    private final Match match;
    private final Map<MatchTeam, Location> teamSpawns = new IdentityHashMap<>();
    private final Map<UUID, Kit> selectedKits = new HashMap<>();
    private final MatchHologramHelper holograms = new MatchHologramHelper();
    private final int lowestSpawnY;

    public SkyWarsMatchData(Match match) {
        this.match = match;
        int minY = Integer.MAX_VALUE;
        for (MatchTeam team : match.getTeams()) {
            Location spawn = match.getSpawnLocation(team);
            teamSpawns.put(team, spawn);
            if (spawn != null) {
                minY = Math.min(minY, spawn.getBlockY());
            }
        }
        this.lowestSpawnY = minY == Integer.MAX_VALUE
                ? match.getArena().getBounds().getLowerY()
                : minY;
    }

    public MatchHologramHelper getHolograms() {
        return holograms;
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
            }
        }
    }

    public int getVoidY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        Location spawn = team == null ? null : teamSpawns.get(team);
        int baseY = spawn != null ? Math.min(spawn.getBlockY(), lowestSpawnY) : lowestSpawnY;
        return baseY - ModeConfig.skyWarsVoidDistance();
    }

    public boolean canExplosionBreak(Block block) {
        return block != null
                && block.getType() != Material.BEDROCK
                && match.getArena().getBounds().contains(block);
    }

    public void handleDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Location loc = player.getLocation();
        boolean inVoid = loc != null
                && (loc.getBlockY() <= getVoidY(player)
                || (match.getArena() != null && match.getArena().getBounds() != null
                && loc.getBlockY() < match.getArena().getBounds().getLowerY()));

        if (inVoid) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
        }

        PlayerUtils.animateDeath(player, true);
        match.markDead(player);
        if (inVoid) {
            player.getInventory().clear();
            player.getInventory().setArmorContents(null);
            player.updateInventory();
        }
        match.addSpectator(player, null, true);

        if (inVoid && match.getArena() != null && match.getArena().getSpectatorSpawn() != null) {
            player.teleport(match.getArena().getSpectatorSpawn());
        } else if (loc != null) {
            player.teleport(loc.add(0, 2, 0));
        }

        if (match.getState() == MatchState.ENDING) {
            event.getDrops().removeIf(i -> i.getType() == Material.POTION || i.getType() == Material.GLASS_BOTTLE
                    || i.getType() == Material.MUSHROOM_SOUP || i.getType() == Material.BOWL);
        }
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

    public void clear() {
        ExplosiveCombatHelper.clearMatch(match);
        holograms.clearAll();
        selectedKits.clear();
    }
}
