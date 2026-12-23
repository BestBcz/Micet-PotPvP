package eu.bcz.micetpvp.skywars;

import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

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

    public void clear() {
        ExplosiveCombatHelper.clearMatch(match);
        holograms.clearAll();
        selectedKits.clear();
    }
}
