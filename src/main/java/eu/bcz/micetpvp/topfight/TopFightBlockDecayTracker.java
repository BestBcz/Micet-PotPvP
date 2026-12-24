package eu.bcz.micetpvp.topfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import net.minecraft.server.v1_7_R4.PacketPlayOutBlockBreakAnimation;
import org.bukkit.Bukkit;
import org.bukkit.Effect;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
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
 * Tracks player-placed blocks in TopFight, broadcasts NMS crack stages during
 * the final 3 seconds, pops block break particles after 8 seconds, and refunds
 * 1 team wool block back to the placing player (capped at the TopFight wool
 * stack limit, default 16) matching Minemen Club Top Fight.
 */
public final class TopFightBlockDecayTracker {

    private static final int TICK_INTERVAL = 5;

    static final class TrackedBlock {
        final long expireAtTick;
        final UUID placerUuid;
        final Material material;
        final byte data;

        TrackedBlock(long expireAtTick, UUID placerUuid, Material material, byte data) {
            this.expireAtTick = expireAtTick;
            this.placerUuid = placerUuid;
            this.material = material;
            this.data = data;
        }
    }

    private final Match match;
    private final Map<BlockVector, TrackedBlock> trackedBlocks = new HashMap<>();
    private final Map<BlockVector, Integer> lastSentStage = new HashMap<>();
    private long currentTick;
    private BukkitTask task;

    public TopFightBlockDecayTracker(Match match) {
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

    public void trackBlock(Block block, UUID placerUuid) {
        if (block == null) {
            return;
        }
        long decayTicks = ModeConfig.topFightDecaySeconds() * 20L;
        trackVector(vectorOf(block), currentTick + decayTicks, placerUuid, block.getType(), block.getData());
    }

    void trackVector(BlockVector vector, long expireAtTick, UUID placerUuid, Material material, byte data) {
        trackedBlocks.put(vector, new TrackedBlock(expireAtTick, placerUuid, material, data));
        lastSentStage.remove(vector);
    }

    public void cancelBlock(Block block) {
        if (block == null) {
            return;
        }
        cancelVector(vectorOf(block));
    }

    void cancelVector(BlockVector vector) {
        trackedBlocks.remove(vector);
        if (lastSentStage.remove(vector) != null) {
            sendCrackPacket(vector, -1);
        }
    }

    public int getTrackedCount() {
        return trackedBlocks.size();
    }

    /**
     * Advances decay state by {@code deltaTicks}. Returns expired block entries
     * so unit tests can verify timing, crack stages, and refund attribution
     * without requiring a running Bukkit scheduler.
     */
    Map<BlockVector, TrackedBlock> advance(long deltaTicks, long crackTicks) {
        currentTick += deltaTicks;
        Map<BlockVector, TrackedBlock> expired = new HashMap<>();

        Iterator<Map.Entry<BlockVector, TrackedBlock>> it = trackedBlocks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockVector, TrackedBlock> entry = it.next();
            BlockVector vector = entry.getKey();
            TrackedBlock tracked = entry.getValue();
            long remaining = tracked.expireAtTick - currentTick;

            if (remaining <= 0L) {
                it.remove();
                expired.put(vector, tracked);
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
        long crackTicks = ModeConfig.topFightDecayCrackSeconds() * 20L;
        Map<BlockVector, TrackedBlock> expired = advance(deltaTicks, crackTicks);
        if (expired.isEmpty()) {
            return;
        }

        World world = match.getArena().getBounds().getWorld();
        for (Map.Entry<BlockVector, TrackedBlock> entry : expired.entrySet()) {
            BlockVector vector = entry.getKey();
            TrackedBlock tracked = entry.getValue();

            lastSentStage.remove(vector);
            sendCrackPacket(vector, -1);

            Block block = world.getBlockAt(vector.getBlockX(), vector.getBlockY(), vector.getBlockZ());
            if (block.getType() != Material.AIR) {
                int effectData = block.getTypeId() + ((block.getData() & 0xF) << 12);
                world.playEffect(block.getLocation(), Effect.STEP_SOUND, effectData);
                block.setTypeId(Material.AIR.getId(), false);
            }
            match.unrecordPlacedBlock(block);
            refundWoolIfEligible(tracked);
        }
    }

    private void refundWoolIfEligible(TrackedBlock tracked) {
        if (tracked == null || tracked.placerUuid == null || tracked.material != Material.WOOL) {
            return;
        }
        if (match.getTeam(tracked.placerUuid) == null) {
            return;
        }
        Player placer = Bukkit.getPlayer(tracked.placerUuid);
        if (placer == null || !placer.isOnline()) {
            return;
        }

        int cap = ModeConfig.topFightMaxWoolRefund();
        int currentWool = countWool(placer);
        if (currentWool >= cap) {
            return;
        }

        MatchTeam team = match.getTeam(tracked.placerUuid);
        byte woolData = team != null
                ? TeamKitColorUtils.getTeamDyeColor(match, team).getWoolData()
                : tracked.data;
        placer.getInventory().addItem(new ItemStack(Material.WOOL, 1, woolData));
        placer.updateInventory();
    }

    private static int countWool(Player player) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == Material.WOOL) {
                total += item.getAmount();
            }
        }
        return total;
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
        trackedBlocks.clear();
    }

    public static int computeCrackStage(long remainingTicks, long crackTicks) {
        if (remainingTicks <= 0L || crackTicks <= 0L || remainingTicks > crackTicks) {
            return -1;
        }
        long elapsed = crackTicks - remainingTicks;
        return (int) Math.min(9L, Math.max(0L, (elapsed * 10L) / crackTicks));
    }

    private void sendCrackPacket(BlockVector vector, int stage) {
        if (Bukkit.getServer() == null) {
            return;
        }
        int entityId = computeBreakerEntityId(vector);
        PacketPlayOutBlockBreakAnimation packet = new PacketPlayOutBlockBreakAnimation(
                entityId,
                vector.getBlockX(),
                vector.getBlockY(),
                vector.getBlockZ(),
                stage
        );

        for (MatchTeam team : match.getTeams()) {
            for (UUID memberUuid : team.getAliveMembers()) {
                sendPacket(Bukkit.getPlayer(memberUuid), packet);
            }
        }
        for (UUID specUuid : match.getSpectators()) {
            sendPacket(Bukkit.getPlayer(specUuid), packet);
        }
    }

    private static void sendPacket(Player player, PacketPlayOutBlockBreakAnimation packet) {
        if (player == null || !player.isOnline() || !(player instanceof CraftPlayer)) {
            return;
        }
        ((CraftPlayer) player).getHandle().playerConnection.sendPacket(packet);
    }

    private static int computeBreakerEntityId(BlockVector vector) {
        int hash = 31 * (31 * vector.getBlockX() + vector.getBlockY()) + vector.getBlockZ();
        return 0x40000000 | (hash & 0x1FFFFFFF);
    }

    private static BlockVector vectorOf(Block block) {
        return new BlockVector(block.getX(), block.getY(), block.getZ());
    }
}
