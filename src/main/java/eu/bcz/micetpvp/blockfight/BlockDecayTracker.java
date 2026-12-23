package eu.bcz.micetpvp.blockfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import net.minecraft.server.v1_7_R4.PacketPlayOutBlockBreakAnimation;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BlockVector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks placed blocks in Block Fight and decays them after the configured
 * duration (default 8s), broadcasting NMS block-crack packets during the final
 * 3 seconds before clearing them back to AIR.
 */
public final class BlockDecayTracker {

    private static final int TICK_INTERVAL = 5;

    private final Match match;
    private final Map<BlockVector, Long> expireTicks = new HashMap<>();
    private final Map<BlockVector, Integer> lastSentStage = new HashMap<>();
    private long currentTick;
    private BukkitTask task;

    public BlockDecayTracker(Match match) {
        this.match = match;
    }

    public void start() {
        if (task != null) {
            return;
        }
        task = new BukkitRunnable() {
            @Override
            public void run() {
                if (match.getState() != MatchState.IN_PROGRESS) {
                    clear();
                    return;
                }
                tick(TICK_INTERVAL);
            }
        }.runTaskTimer(MicetPvP.getInstance(), TICK_INTERVAL, TICK_INTERVAL);
    }

    public void trackBlock(Block block) {
        if (block == null) {
            return;
        }
        long decayTicks = ModeConfig.blockFightDecaySeconds() * 20L;
        trackVector(vectorOf(block), currentTick + decayTicks);
    }

    void trackVector(BlockVector vector, long expireAtTick) {
        expireTicks.put(vector, expireAtTick);
        lastSentStage.remove(vector);
    }

    public void cancelBlock(Block block) {
        if (block == null) {
            return;
        }
        cancelVector(vectorOf(block));
    }

    void cancelVector(BlockVector vector) {
        expireTicks.remove(vector);
        if (lastSentStage.remove(vector) != null) {
            sendCrackPacket(vector, -1);
        }
    }

    public int getTrackedCount() {
        return expireTicks.size();
    }

    /**
     * Advances decay state by {@code deltaTicks}. Returns the vectors that expired
     * during this step (useful for both runtime clearing and deterministic unit tests).
     */
    Set<BlockVector> advance(long deltaTicks, long crackTicks) {
        currentTick += deltaTicks;
        Set<BlockVector> expired = new HashSet<>();

        Iterator<Map.Entry<BlockVector, Long>> it = expireTicks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockVector, Long> entry = it.next();
            BlockVector vector = entry.getKey();
            long remaining = entry.getValue() - currentTick;

            if (remaining <= 0L) {
                it.remove();
                expired.add(vector);
            } else {
                int stage = computeCrackStage(remaining, crackTicks);
                if (stage >= 0) {
                    Integer prev = lastSentStage.get(vector);
                    if (prev == null || prev != stage) {
                        lastSentStage.put(vector, stage);
                        sendCrackPacket(vector, stage);
                    }
                }
            }
        }
        return expired;
    }

    private void tick(long deltaTicks) {
        long crackTicks = ModeConfig.blockFightDecayCrackSeconds() * 20L;
        Set<BlockVector> expired = advance(deltaTicks, crackTicks);
        if (expired.isEmpty()) {
            return;
        }

        World world = match.getArena().getBounds().getWorld();
        for (BlockVector vector : expired) {
            lastSentStage.remove(vector);
            sendCrackPacket(vector, -1);
            Block block = world.getBlockAt(vector.getBlockX(), vector.getBlockY(), vector.getBlockZ());
            if (block.getType() != Material.AIR) {
                block.setTypeId(Material.AIR.getId(), false);
            }
            match.unrecordPlacedBlock(block);
        }
    }

    public void clear() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (BlockVector vector : new HashSet<>(lastSentStage.keySet())) {
            sendCrackPacket(vector, -1);
        }
        lastSentStage.clear();
        expireTicks.clear();
    }

    public static int computeCrackStage(long remainingTicks, long crackTicks) {
        if (remainingTicks <= 0L || crackTicks <= 0L || remainingTicks > crackTicks) {
            return -1;
        }
        long elapsed = crackTicks - remainingTicks;
        return (int) Math.min(9L, Math.max(0L, (elapsed * 10L) / crackTicks));
    }

    private void sendCrackPacket(BlockVector vector, int stage) {
        if (Bukkit.getServer() == null || match == null) {
            return;
        }
        int breakerId = breakerEntityId(vector);
        PacketPlayOutBlockBreakAnimation packet = new PacketPlayOutBlockBreakAnimation(
                breakerId, vector.getBlockX(), vector.getBlockY(), vector.getBlockZ(), stage);

        Set<UUID> recipients = new HashSet<>(match.getSpectators());
        for (MatchTeam team : match.getTeams()) {
            recipients.addAll(team.getAliveMembers());
        }
        for (UUID uuid : recipients) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && player instanceof CraftPlayer) {
                ((CraftPlayer) player).getHandle().playerConnection.sendPacket(packet);
            }
        }
    }

    private static int breakerEntityId(BlockVector vector) {
        int hash = vector.getBlockX() * 73856093 ^ vector.getBlockY() * 19349663 ^ vector.getBlockZ() * 83492791;
        return 0x40000000 | (hash & 0x3FFFFFFF);
    }

    private static BlockVector vectorOf(Block block) {
        return new BlockVector(block.getX(), block.getY(), block.getZ());
    }
}
