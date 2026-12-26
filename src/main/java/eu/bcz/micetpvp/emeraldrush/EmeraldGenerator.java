package eu.bcz.micetpvp.emeraldrush;

import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.revils.revilspvp.kt.util.ItemBuilder;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * Single emerald generator node in an Emerald Rush arena.
 */
public final class EmeraldGenerator {

    private final Location dropLocation;
    private final boolean mid;
    private final int intervalSeconds;
    private int remainingSeconds;
    private MatchHologramHelper.Handle hologram = MatchHologramHelper.Handle.NOOP;

    public EmeraldGenerator(Location blockLocation, boolean mid, int intervalSeconds) {
        this.dropLocation = blockLocation.clone().add(0.5D, 1.15D, 0.5D);
        this.mid = mid;
        this.intervalSeconds = Math.max(1, intervalSeconds);
        this.remainingSeconds = this.intervalSeconds;
    }

    public Location getDropLocation() {
        return dropLocation.clone();
    }

    public boolean isMid() {
        return mid;
    }

    public int getRemainingSeconds() {
        return remainingSeconds;
    }

    static final double HOLOGRAM_Y_OFFSET = 2.85D;

    public void attachHologram(MatchHologramHelper holograms) {
        if (holograms == null) {
            return;
        }
        String label = mid ? "&b&lMid Emerald" : "&bEmerald Generator";
        this.hologram = holograms.create(
                dropLocation.clone().add(0.0D, HOLOGRAM_Y_OFFSET, 0.0D),
                label,
                formatCountdown()
        );
    }

    public void tickOneSecond(int maxNearbyDrops) {
        remainingSeconds--;
        if (remainingSeconds <= 0) {
            remainingSeconds = intervalSeconds;
            spawnEmeraldIfBelowCap(maxNearbyDrops);
        }
        hologram.setLine(1, formatCountdown());
    }

    private void spawnEmeraldIfBelowCap(int maxNearbyDrops) {
        if (dropLocation.getWorld() == null) {
            return;
        }
        int existing = 0;
        for (Item item : dropLocation.getWorld().getEntitiesByClass(Item.class)) {
            if (item == null || item.isDead()) {
                continue;
            }
            Location loc = item.getLocation();
            if (Math.abs(loc.getX() - dropLocation.getX()) <= 2.5D
                    && Math.abs(loc.getY() - dropLocation.getY()) <= 2.5D
                    && Math.abs(loc.getZ() - dropLocation.getZ()) <= 2.5D) {
                ItemStack stack = item.getItemStack();
                if (stack != null && stack.getType() == Material.EMERALD) {
                    existing += stack.getAmount();
                }
            }
        }
        if (existing >= maxNearbyDrops) {
            return;
        }

        ItemStack emerald = ItemBuilder.of(Material.EMERALD, 1)
                .name(ChatColor.AQUA + "Emerald " + ChatColor.GRAY + "(Deposit At Base)")
                .build();
        Item dropped = dropLocation.getWorld().dropItem(dropLocation, emerald);
        dropped.setVelocity(new Vector(0.0D, 0.08D, 0.0D));
    }

    public void cleanup() {
        hologram.delete();
        hologram = MatchHologramHelper.Handle.NOOP;
    }

    private String formatCountdown() {
        int mins = remainingSeconds / 60;
        int secs = remainingSeconds % 60;
        return String.format("&fSpawning in &b%02d:%02d", mins, secs);
    }
}
