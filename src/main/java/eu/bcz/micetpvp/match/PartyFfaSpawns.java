package eu.bcz.micetpvp.match;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import java.util.*;

public final class PartyFfaSpawns {
    private PartyFfaSpawns() { }

    public static List<Location> resolve(Location center, int count) {
        if (center == null || center.getWorld() == null || count < 2) return null;
        List<Location> result = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            Location candidate = center.clone().add(Math.cos(angle) * 2, 0, Math.sin(angle) * 2);
            Location grounded = null;
            for (int y = Math.min(center.getWorld().getMaxHeight() - 2, candidate.getBlockY()); y > 0; y--) {
                Block feet = center.getWorld().getBlockAt(candidate.getBlockX(), y, candidate.getBlockZ());
                Material floor = feet.getRelative(BlockFace.DOWN).getType();
                if (feet.getType() == Material.AIR && feet.getRelative(BlockFace.UP).getType() == Material.AIR
                        && floor.isOccluding()) {
                    grounded = new Location(center.getWorld(), candidate.getX(), y, candidate.getZ());
                    grounded.setDirection(center.toVector().setY(y).subtract(grounded.toVector()));
                    break;
                }
            }
            if (grounded == null) return null;
            result.add(grounded);
        }
        return result;
    }
}
