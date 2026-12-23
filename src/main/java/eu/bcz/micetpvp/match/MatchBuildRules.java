package eu.bcz.micetpvp.match;

import eu.revils.revilspvp.kt.util.Cuboid;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Shared by normal block events and bot navigation preflight checks. */
public final class MatchBuildRules {
    private MatchBuildRules() {}
    public static boolean active(Match match, Player player) {
        return match != null && match.getState() == MatchState.IN_PROGRESS && match.allowsBuilding()
                && match.getTeam(player.getUniqueId()) != null
                && player.getWorld() == match.getArena().getBounds().getWorld()
                && (match.getBedFightData() == null || !match.getBedFightData().isRespawning(player))
                && (match.getFireballFightData() == null || !match.getFireballFightData().isRespawning(player))
                && (match.getEmeraldRushData() == null || !match.getEmeraldRushData().isRespawning(player));
    }
    public static boolean canBreak(Match match, Player player, Block block) {
        if (!active(match, player) || !match.getArena().getBounds().contains(block) || !match.canBeBroken(block)) return false;
        if (block.getType() == Material.BED_BLOCK && match.getBedFightData() != null) {
            MatchTeam owner = match.getBedFightData().getBedOwner(block);
            return owner != null && owner != match.getTeam(player.getUniqueId());
        }
        if (block.getType() == Material.BED_BLOCK && match.getFireballFightData() != null) {
            MatchTeam owner = match.getFireballFightData().getBedOwner(block);
            return owner != null && owner != match.getTeam(player.getUniqueId());
        }
        if (match.getEmeraldRushData() != null && match.getEmeraldRushData().isLifeBlock(block)) {
            MatchTeam owner = match.getEmeraldRushData().getLifeBlockOwner(block);
            return owner != null && owner != match.getTeam(player.getUniqueId());
        }
        return true;
    }
    public static boolean canPlace(Match match, Player player, Block placedBlock) {
        if (!active(match, player) || !match.getArena().getBounds().contains(placedBlock)) return false;
        if (match.getKitType().isBedFight()) {
            return placedBlock.getY() <= match.getBedFightData().getMaxBuildY(player)
                    && !match.getBedFightData().isSpawnBuildProtected(placedBlock);
        }
        if (match.getKitType().isFireballFight()) {
            return placedBlock.getY() <= match.getFireballFightData().getMaxBuildY(player)
                    && !match.getFireballFightData().isSpawnBuildProtected(placedBlock);
        }
        if (match.getKitType().isBlockFight()) {
            return placedBlock.getY() <= match.getBlockFightData().getMaxBuildY(player)
                    && !match.getBlockFightData().isSpawnBuildProtected(placedBlock);
        }
        if (match.getKitType().isEmeraldRush()) {
            return placedBlock.getY() <= match.getEmeraldRushData().getMaxBuildY(player)
                    && !match.getEmeraldRushData().isSpawnBuildProtected(placedBlock);
        }
        if (match.getKitType().isSkyWars() || match.getKitType().isTopFight()
                || match.getKitType().getId().equalsIgnoreCase("CAVEUHC")) return true;
        Cuboid bounds = match.getArena().getBounds();
        for (int x = -6; x <= 6; x++) for (int y = -6; y <= 6; y++) for (int z = -6; z <= 6; z++) {
            if (x == 0 && y == 0 && z == 0) continue;
            Block current = placedBlock.getRelative(x, y, z);
            if (current.isEmpty() || current.isLiquid() || current.getType().name().contains("LOG")
                    || current.getType().name().contains("LEAVES")) continue;
            if (current.getType() == Material.GLASS && (Math.abs(current.getX() - bounds.getLowerX()) <= 3
                    || Math.abs(current.getX() - bounds.getUpperX()) <= 3
                    || Math.abs(current.getZ() - bounds.getLowerZ()) <= 3
                    || Math.abs(current.getZ() - bounds.getUpperZ()) <= 3)) continue;
            if (!match.canBeBroken(current)) return true;
        }
        return false;
    }
}
