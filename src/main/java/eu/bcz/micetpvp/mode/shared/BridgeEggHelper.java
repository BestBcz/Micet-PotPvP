package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchBuildRules;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.revils.revilspvp.kt.util.ItemBuilder;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridge Egg mechanic (used by Emerald Rush): throws an egg that trails a
 * team-colored wool bridge underneath its flight path.
 */
public final class BridgeEggHelper {

    public static final String ITEM_NAME = ChatColor.GREEN + "Bridge Egg";
    private static final String LORE_MARKER = ChatColor.GRAY + "Creates a wool bridge along its path.";

    private static final Map<UUID, TrackedBridgeEgg> ACTIVE = new ConcurrentHashMap<>();

    private BridgeEggHelper() {
    }

    public static ItemStack createBridgeEgg(int amount) {
        return ItemBuilder.of(Material.EGG, amount)
                .name(ITEM_NAME)
                .addToLore(LORE_MARKER)
                .build();
    }

    public static boolean isBridgeEggItem(ItemStack item) {
        if (item == null || item.getType() != Material.EGG || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && ITEM_NAME.equals(meta.getDisplayName());
    }

    public static void trackEgg(Match match, Player shooter, Egg egg, int maxBlocks) {
        MatchTeam team = match.getTeam(shooter.getUniqueId());
        if (team == null) {
            return;
        }
        byte woolData = TeamKitColorUtils.getTeamDyeColor(match, team).getWoolData();
        Location start = shooter.getLocation().clone();

        TrackedBridgeEgg tracked = new TrackedBridgeEgg(match, egg);
        ACTIVE.put(egg.getUniqueId(), tracked);

        tracked.task = new BukkitRunnable() {
            int ticks = 0;
            int placed = 0;

            @Override
            public void run() {
                ticks++;
                if (egg.isDead() || match.getState() != MatchState.IN_PROGRESS
                        || placed >= maxBlocks || ticks > 45
                        || !match.getArena().getBounds().contains(egg.getLocation())) {
                    ACTIVE.remove(egg.getUniqueId());
                    tracked.cancel();
                    return;
                }

                // Wait 2 ticks so the bridge starts ahead of the player rather than inside them.
                if (ticks < 2) {
                    return;
                }

                Location base = egg.getLocation().clone().subtract(0.0D, 2.0D, 0.0D);
                if (base.distanceSquared(start) < 1.5D) {
                    return;
                }

                Block center = base.getBlock();
                boolean placedAny = tryPlaceWool(match, shooter, center, woolData);
                if (placedAny) {
                    placed++;
                    center.getWorld().playSound(center.getLocation(), Sound.STEP_WOOL, 0.5F, 1.2F);
                }

                // Place one adjacent block along the orthogonal axis for reliable footing.
                if (placed < maxBlocks) {
                    Block side = Math.abs(egg.getVelocity().getX()) >= Math.abs(egg.getVelocity().getZ())
                            ? center.getRelative(0, 0, 1)
                            : center.getRelative(1, 0, 0);
                    if (tryPlaceWool(match, shooter, side, woolData)) {
                        placed++;
                    }
                }
            }
        }.runTaskTimer(MicetPvP.getInstance(), 1L, 1L);
    }

    private static boolean tryPlaceWool(Match match, Player shooter, Block block, byte woolData) {
        if (block == null || block.getType() != Material.AIR) {
            return false;
        }
        if (!MatchBuildRules.canPlace(match, shooter, block)) {
            return false;
        }
        block.setTypeIdAndData(Material.WOOL.getId(), woolData, false);
        match.recordPlacedBlock(block);
        return true;
    }

    public static void clearMatch(Match match) {
        if (match == null) {
            return;
        }
        Iterator<Map.Entry<UUID, TrackedBridgeEgg>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, TrackedBridgeEgg> entry = it.next();
            if (entry.getValue().match == match) {
                entry.getValue().cancel();
                it.remove();
            }
        }
    }

    private static final class TrackedBridgeEgg {
        final Match match;
        final Egg egg;
        BukkitTask task;

        TrackedBridgeEgg(Match match, Egg egg) {
            this.match = match;
            this.egg = egg;
        }

        void cancel() {
            if (task != null) {
                task.cancel();
                task = null;
            }
            if (egg != null && !egg.isDead()) {
                egg.remove();
            }
        }
    }
}
