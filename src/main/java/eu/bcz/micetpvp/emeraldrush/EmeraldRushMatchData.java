package eu.bcz.micetpvp.emeraldrush;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotNavigationTask;
import eu.bcz.micetpvp.event.npc.PacketPlayerNpc;
import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import eu.bcz.micetpvp.match.listener.MatchDeathMessageListener;
import eu.bcz.micetpvp.mode.shared.BridgeEggHelper;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.bcz.micetpvp.util.VisibilityUtils;
import eu.revils.revilspvp.kt.util.Cuboid;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BlockVector;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Runtime state for Emerald Rush (2 teams: Blue vs Red).
 */
public final class EmeraldRushMatchData {

    private static final double MID_GENERATOR_MAX_DIST_SQ = 14.0D * 14.0D;
    private static final double SHOP_SCAN_MAX_DIST_SQ = 12.0D * 12.0D;
    static final double SHOP_HOLOGRAM_Y_OFFSET = 2.85D;
    static final double LIFE_BLOCK_HOLOGRAM_Y_OFFSET = 2.60D;

    private static final BiConsumer<Player, PacketWrapper<?>> PACKET_SENDER = PacketPlayerNpc::sendPacket;

    public enum ArmorTier {
        LEATHER,
        IRON,
        DIAMOND
    }

    private final Match match;
    private final Map<MatchTeam, Location> teamSpawns = new IdentityHashMap<>();
    private final Map<MatchTeam, Integer> teamLives = new IdentityHashMap<>();
    private final Map<MatchTeam, BlockVector> teamLifeBlocks = new IdentityHashMap<>();
    private final Map<BlockVector, MatchTeam> lifeBlockOwners = new HashMap<>();
    private final Map<MatchTeam, Long> lifeBlockRespawnAtMillis = new IdentityHashMap<>();
    private final Map<MatchTeam, MatchHologramHelper.Handle> lifeBlockHolograms = new IdentityHashMap<>();
    private final Map<MatchTeam, Location> shopLocations = new IdentityHashMap<>();
    private final Map<MatchTeam, PacketPlayerNpc> shopNpcs = new IdentityHashMap<>();
    private final Set<UUID> shopNpcViewers = new HashSet<>();
    private final List<EmeraldGenerator> generators = new ArrayList<>();

    private final Map<UUID, Kit> respawnKits = new HashMap<>();
    private final Map<UUID, ArmorTier> armorTiers = new HashMap<>();
    private final Set<UUID> respawning = new HashSet<>();
    private final Map<UUID, Integer> spawnProtectionDeadlines = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Long> fireballCooldowns = new HashMap<>();
    private final Map<UUID, EntityDamageEvent> pendingDeathDamageEvents = new HashMap<>();
    private final Map<UUID, Vector> pendingDeathVelocities = new HashMap<>();
    private final List<BukkitTask> scheduledTasks = new ArrayList<>();
    private final MatchHologramHelper holograms = new MatchHologramHelper();
    private BukkitTask matchTickTask;
    private long matchStartMillis;

    public EmeraldRushMatchData(Match match) {
        this.match = match;
        int startingLives = ModeConfig.emeraldRushStartingLives();
        for (MatchTeam team : match.getTeams()) {
            teamSpawns.put(team, match.getSpawnLocation(team));
            teamLives.put(team, startingLives);
        }
        scanArenaFeatures();
    }

    public List<EmeraldGenerator> getGenerators() {
        return Collections.unmodifiableList(generators);
    }

    public MatchHologramHelper getHolograms() {
        return holograms;
    }

    public Map<UUID, Long> getFireballCooldowns() {
        return fireballCooldowns;
    }

    public int getLives(MatchTeam team) {
        return team == null ? 0 : teamLives.getOrDefault(team, 0);
    }

    /**
     * Spendable respawns exclude the team's 1 active life so players cannot
     * purchase away their last life in the shop (matching MMC Emerald Rush).
     */
    public int getSpendableRespawns(MatchTeam team) {
        return Math.max(0, getLives(team) - 1);
    }

    public int getTotalBuyingPower(Player player, MatchTeam team) {
        return countInventoryEmeralds(player) + getSpendableRespawns(team);
    }

    public boolean isFinalLife(MatchTeam team) {
        return getLives(team) <= 1;
    }

    public int getUnlockRemainingSeconds(EmeraldRushShopItem item) {
        if (item == null) {
            return 0;
        }
        int delay = item.getUnlockDelaySeconds();
        if (delay <= 0 || matchStartMillis <= 0L) {
            return 0;
        }
        long elapsedSeconds = Math.max(0L, (System.currentTimeMillis() - matchStartMillis) / 1000L);
        return (int) Math.max(0L, delay - elapsedSeconds);
    }

    void setMatchStartMillis(long matchStartMillis) {
        this.matchStartMillis = matchStartMillis;
    }

    public boolean isFinalDeath(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return team == null || isFinalLife(team);
    }

    public int getKills(UUID playerUuid) {
        return kills.getOrDefault(playerUuid, 0);
    }

    public MatchTeam getLifeBlockOwner(Block block) {
        return block == null ? null : lifeBlockOwners.get(vectorOf(block));
    }

    public boolean isLifeBlock(Block block) {
        return getLifeBlockOwner(block) != null;
    }

    public boolean isLifeBlockOnCooldown(MatchTeam team) {
        Long until = lifeBlockRespawnAtMillis.get(team);
        return until != null && System.currentTimeMillis() < until;
    }

    public boolean canExplosionBreak(Block block) {
        if (block == null || isLifeBlock(block) || block.getType() == Material.EMERALD_BLOCK) {
            return false;
        }
        return match.isPlacedBlock(block);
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
        shopNpcViewers.remove(uuid);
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
        int ticks = ModeConfig.emeraldRushSpawnProtectionTicks();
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
            if (spawn != null && spawn.getWorld() == block.getWorld()) {
                int relY = block.getY() - spawn.getBlockY();
                if (relY >= 0 && relY <= 1
                        && Math.abs(block.getX() - spawn.getBlockX()) <= 1
                        && Math.abs(block.getZ() - spawn.getBlockZ()) <= 1) {
                    return true;
                }
            }
        }
        for (Location shopLoc : shopLocations.values()) {
            if (shopLoc != null && shopLoc.getWorld() == block.getWorld()) {
                int relY = block.getY() - shopLoc.getBlockY();
                if (relY >= 0 && relY <= 1
                        && Math.abs(block.getX() - shopLoc.getBlockX()) <= 1
                        && Math.abs(block.getZ() - shopLoc.getBlockZ()) <= 1) {
                    return true;
                }
            }
        }
        return false;
    }

    public int getMaxBuildY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() + ModeConfig.emeraldRushMaxBuildHeight();
    }

    public int getVoidY(Player player) {
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        return getTeamSpawn(team).getBlockY() - ModeConfig.emeraldRushVoidDistance();
    }

    public void setRespawnKit(Player player, Kit kit) {
        if (kit == null) {
            respawnKits.remove(player.getUniqueId());
        } else {
            respawnKits.put(player.getUniqueId(), kit);
        }
    }

    public ArmorTier getArmorTier(Player player) {
        return player == null ? ArmorTier.IRON : armorTiers.getOrDefault(player.getUniqueId(), ArmorTier.IRON);
    }

    public void setArmorTier(Player player, ArmorTier tier) {
        if (player != null && tier != null) {
            ArmorTier existing = getArmorTier(player);
            if (tier.ordinal() > existing.ordinal()) {
                armorTiers.put(player.getUniqueId(), tier);
            }
        }
    }

    public void applyArmorTier(Player player) {
        if (player == null) {
            return;
        }
        ArmorTier tier = getArmorTier(player);
        if (tier == ArmorTier.LEATHER) {
            return;
        }
        ItemStack[] armor = player.getInventory().getArmorContents();
        if (armor == null || armor.length < 4) {
            armor = new ItemStack[4];
        }
        if (tier == ArmorTier.IRON) {
            armor[0] = unbreakingArmor(Material.IRON_BOOTS);
            armor[1] = unbreakingArmor(Material.IRON_LEGGINGS);
        } else if (tier == ArmorTier.DIAMOND) {
            armor[0] = unbreakingArmor(Material.DIAMOND_BOOTS);
            armor[1] = unbreakingArmor(Material.DIAMOND_LEGGINGS);
        }
        player.getInventory().setArmorContents(armor);
        player.updateInventory();
    }

    private static ItemStack unbreakingArmor(Material material) {
        ItemStack stack = new ItemStack(material, 1);
        org.bukkit.inventory.meta.ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.spigot().setUnbreakable(true);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public void applyTeamColors(Player player) {
        TeamKitColorUtils.applyWoolAndLeatherColors(match, player);
    }

    public void preparePlayersAtStart() {
        this.matchStartMillis = System.currentTimeMillis();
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
                applyArmorTier(player);
            }
        }

        spawnShopNpcs();
        createLifeBlockHolograms();
        for (EmeraldGenerator generator : generators) {
            generator.attachHologram(holograms);
        }
        startMatchTickTask();
    }

    /**
     * Checks if the player is near their own Life Block and deposits carried emeralds.
     */
    public boolean tryDepositNearLifeBlock(Player player) {
        if (player == null || isRespawning(player)) {
            return false;
        }
        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null) {
            return false;
        }
        BlockVector lifeVec = teamLifeBlocks.get(team);
        if (lifeVec == null) {
            return false;
        }
        double radius = ModeConfig.emeraldRushDepositRadius();
        double dx = player.getLocation().getX() - (lifeVec.getBlockX() + 0.5D);
        double dy = player.getLocation().getY() - (lifeVec.getBlockY() + 0.5D);
        double dz = player.getLocation().getZ() - (lifeVec.getBlockZ() + 0.5D);
        if (dx * dx + dy * dy + dz * dz > radius * radius) {
            return false;
        }
        return depositEmeralds(player);
    }

    public boolean depositEmeralds(Player player) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null) {
            return false;
        }
        int emeralds = countInventoryEmeralds(player);
        if (emeralds <= 0) {
            return false;
        }
        // Per MMC Emerald Rush rules: once on final life (0 lives), emeralds no longer grant lives
        // but remain usable directly as currency in the shop.
        if (getLives(team) <= 0) {
            return false;
        }

        consumeInventoryEmeralds(player, emeralds);
        int updated = getLives(team) + emeralds;
        teamLives.put(team, updated);
        updateLifeBlockHologram(team);

        player.playSound(player.getLocation(), Sound.LEVEL_UP, 1.0F, 1.4F);
        player.sendMessage(ChatColor.AQUA + "+" + emeralds + ChatColor.WHITE + (emeralds == 1 ? " Life" : " Lives")
                + ChatColor.GRAY + " deposited (" + ChatColor.AQUA + updated + ChatColor.WHITE + " total" + ChatColor.GRAY + ").");
        return true;
    }

    public boolean canAfford(Player player, EmeraldRushShopItem item) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null || item == null) {
            return false;
        }
        if (getUnlockRemainingSeconds(item) > 0) {
            return false;
        }
        ArmorTier upgrade = item.getArmorUpgradeTier();
        if (upgrade != null && getArmorTier(player).ordinal() >= upgrade.ordinal()) {
            return false;
        }
        return getTotalBuyingPower(player, team) >= item.getCost();
    }

    /**
     * Pure purchase transaction matching MMC Emerald Rush: consumes inventory
     * Emeralds FIRST, then deducts any remainder from spendable respawns
     * (never spending the team's final active life).
     */
    boolean deductCost(Player player, MatchTeam team, int cost) {
        if (cost <= 0) {
            return true;
        }
        int emeralds = countInventoryEmeralds(player);
        int spendableRespawns = getSpendableRespawns(team);
        if (emeralds + spendableRespawns < cost) {
            return false;
        }

        int fromEmeralds = Math.min(emeralds, cost);
        if (fromEmeralds > 0) {
            consumeInventoryEmeralds(player, fromEmeralds);
        }

        int fromLives = cost - fromEmeralds;
        if (fromLives > 0) {
            int remaining = getLives(team) - fromLives;
            teamLives.put(team, remaining);
            updateLifeBlockHologram(team);
        }
        return true;
    }

    public boolean purchaseItem(Player player, EmeraldRushShopItem item) {
        if (match.getState() != MatchState.IN_PROGRESS || isRespawning(player)) {
            return false;
        }
        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null || item == null) {
            return false;
        }

        int lockRemaining = getUnlockRemainingSeconds(item);
        if (lockRemaining > 0) {
            player.sendMessage(ChatColor.RED + item.getDisplayName() + " is available in "
                    + String.format("%02d:%02d", lockRemaining / 60, lockRemaining % 60) + "!");
            player.playSound(player.getLocation(), Sound.VILLAGER_NO, 1.0F, 1.0F);
            return false;
        }

        ArmorTier upgrade = item.getArmorUpgradeTier();
        if (upgrade != null && getArmorTier(player).ordinal() >= upgrade.ordinal()) {
            player.sendMessage(ChatColor.RED + "You already own this armor tier or better.");
            player.playSound(player.getLocation(), Sound.VILLAGER_NO, 1.0F, 1.0F);
            return false;
        }

        if (!deductCost(player, team, item.getCost())) {
            player.sendMessage(ChatColor.RED + "Can't purchase " + item.getDisplayName());
            player.playSound(player.getLocation(), Sound.VILLAGER_NO, 1.0F, 1.0F);
            return false;
        }

        item.grantTo(match, this, player);
        player.playSound(player.getLocation(), Sound.NOTE_PLING, 1.0F, 1.6F);
        player.sendMessage(ChatColor.AQUA + "Purchased " + ChatColor.WHITE + item.getDisplayName() + ChatColor.GRAY + ".");
        return true;
    }

    public int countInventoryEmeralds(Player player) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == Material.EMERALD) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    void consumeInventoryEmeralds(Player player, int amount) {
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() != Material.EMERALD) {
                continue;
            }
            if (stack.getAmount() <= remaining) {
                remaining -= stack.getAmount();
                contents[i] = null;
            } else {
                stack.setAmount(stack.getAmount() - remaining);
                remaining = 0;
            }
        }
        player.getInventory().setContents(contents);
        player.updateInventory();
    }

    public boolean destroyLifeBlock(Player breaker, MatchTeam owner) {
        if (owner == null || getLives(owner) <= 0 || isLifeBlockOnCooldown(owner)) {
            return false;
        }

        int updated = Math.max(0, getLives(owner) - 1);
        teamLives.put(owner, updated);

        BlockVector vec = teamLifeBlocks.get(owner);
        if (vec != null && match.getArena() != null && match.getArena().getBounds() != null) {
            World world = match.getArena().getBounds().getWorld();
            if (world != null) {
                world.getBlockAt(vec.getBlockX(), vec.getBlockY(), vec.getBlockZ())
                        .setTypeId(Material.AIR.getId(), false);
            }
        }

        if (updated > 0) {
            long respawnDelayMs = ModeConfig.emeraldRushLifeBlockRespawnSeconds() * 1000L;
            lifeBlockRespawnAtMillis.put(owner, System.currentTimeMillis() + respawnDelayMs);
        } else {
            lifeBlockRespawnAtMillis.remove(owner);
        }
        updateLifeBlockHologram(owner);

        String ownerName = getTeamDisplayName(owner);
        String breakerColor = breaker == null ? ChatColor.WHITE.toString()
                : getTeamChatColor(match.getPreviousTeam(breaker.getUniqueId())).toString();
        String breakerName = breaker == null ? "Unknown" : breaker.getName();
        String suffix = updated > 0
                ? ChatColor.GRAY + " (" + ChatColor.WHITE + updated + ChatColor.GRAY + " left)"
                : ChatColor.RED + " (No lives left!)";

        match.messageAll(ownerName + ChatColor.RED + "'s life block was destroyed by "
                + breakerColor + breakerName + suffix);

        match.playSoundAll(Sound.ENDERDRAGON_GROWL, 1.0F);
        return true;
    }

    /**
     * Decrements a team's life count on death. Returns {@code true} if the team
     * had 1 or fewer lives BEFORE this death (meaning 0 respawns left -> final elimination).
     */
    boolean consumeLifeForDeath(MatchTeam team) {
        if (team == null) {
            return true;
        }
        int current = getLives(team);
        if (current <= 1) {
            teamLives.put(team, 0);
            updateLifeBlockHologram(team);
            removeLifeBlockPermanently(team);
            return true;
        }
        int remaining = current - 1;
        teamLives.put(team, remaining);
        updateLifeBlockHologram(team);
        return false;
    }

    private void removeLifeBlockPermanently(MatchTeam team) {
        lifeBlockRespawnAtMillis.remove(team);
        BlockVector vec = teamLifeBlocks.get(team);
        if (vec != null && match.getArena() != null && match.getArena().getBounds() != null) {
            World world = match.getArena().getBounds().getWorld();
            if (world != null) {
                world.getBlockAt(vec.getBlockX(), vec.getBlockY(), vec.getBlockZ())
                        .setTypeId(Material.AIR.getId(), false);
            }
        }
    }

    public void handleDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (isRespawning(player)) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
            return;
        }
        player.closeInventory();
        MatchTeam team = match.getTeam(player.getUniqueId());

        PlayerUtils.animateDeath(player, true);
        recordKill(player, resolveKiller(player, player.getKiller()));

        if (consumeLifeForDeath(team)) {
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
        if (team == null || isFinalLife(team) || !respawning.add(player.getUniqueId())) {
            return;
        }

        consumeLifeForDeath(team);
        Player killer = resolveKiller(player, suggestedKiller);
        recordKill(player, killer);
        MatchDeathMessageListener.broadcast(match, player, killer, false);
        PlayerUtils.animateDeath(player, true);
        enterRespawnState(player);
    }

    public boolean prepareNonFinalDeath(Player player, Player suggestedKiller, EntityDamageEvent damageEvent) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        UUID playerUuid = player.getUniqueId();
        if (team == null || isFinalLife(team) || !respawning.add(playerUuid)) {
            return false;
        }

        consumeLifeForDeath(team);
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
        player.closeInventory();

        // Consumables & bought weapons are cleared; permanent armor upgrades
        // (Iron/Diamond) are re-applied on respawn.
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.updateInventory();

        match.addSpectator(player, null, true);
        teleportAfterDeath(player);
        player.setAllowFlight(true);
        player.setFlying(true);

        int delayTicks = ModeConfig.emeraldRushRespawnDelayTicks();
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
        applyArmorTier(player);

        player.setAllowFlight(false);
        player.setFlying(false);
        VisibilityUtils.updateVisibility(player);
        repairRespawnPosition(player);
        respawnShopNpcsFor(player);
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

    private void spawnShopNpcs() {
        for (Map.Entry<MatchTeam, Location> entry : shopLocations.entrySet()) {
            Location loc = entry.getValue();
            if (loc == null || loc.getWorld() == null) {
                continue;
            }
            PacketPlayerNpc npc = new PacketPlayerNpc(
                    loc,
                    ChatColor.AQUA.toString() + ChatColor.BOLD + "Item Shop",
                    Material.EMERALD,
                    "",
                    ""
            );
            shopNpcs.put(entry.getKey(), npc);
            EmeraldRushListener.registerShopNpc(npc.getEntityId(), match, this);
            holograms.create(loc.clone().add(0.0D, SHOP_HOLOGRAM_Y_OFFSET, 0.0D),
                    "&b&lItem Shop", "&7Right-Click to Open");
        }
        syncShopNpcsForMatch();
    }

    boolean canReachShop(Player player, int entityId) {
        if (!player.isOnline() || !shopNpcViewers.contains(player.getUniqueId())) return false;
        for (PacketPlayerNpc npc : shopNpcs.values()) {
            if (npc.getEntityId() == entityId) return npc.inRange(player);
        }
        return false;
    }

    public void syncShopNpcsForMatch() {
        if (shopNpcs.isEmpty() || Bukkit.getServer() == null) {
            return;
        }
        for (MatchTeam team : match.getTeams()) {
            for (UUID memberId : team.getAllMembers()) {
                Player player = Bukkit.getPlayer(memberId);
                if (player != null && player.isOnline()) {
                    spawnShopNpcsFor(player);
                }
            }
        }
        for (UUID spectatorId : match.getSpectators()) {
            Player spectator = Bukkit.getPlayer(spectatorId);
            if (spectator != null && spectator.isOnline()) {
                spawnShopNpcsFor(spectator);
            }
        }
    }

    public void spawnShopNpcsFor(Player viewer) {
        if (viewer == null || !viewer.isOnline() || shopNpcs.isEmpty()) {
            return;
        }
        if (!PacketPlayerNpc.isReadyForPackets(viewer)) {
            return;
        }
        if (!shopNpcViewers.add(viewer.getUniqueId())) {
            return;
        }
        MicetPvP plugin = MicetPvP.getInstance();
        for (PacketPlayerNpc npc : shopNpcs.values()) {
            npc.spawnFor(viewer, plugin, PACKET_SENDER);
        }
    }

    private void respawnShopNpcsFor(Player viewer) {
        if (viewer == null || !viewer.isOnline() || shopNpcs.isEmpty()) {
            return;
        }
        shopNpcViewers.remove(viewer.getUniqueId());
        for (PacketPlayerNpc npc : shopNpcs.values()) {
            npc.destroyFor(viewer, PACKET_SENDER);
        }
        MicetPvP plugin = MicetPvP.getInstance();
        if (plugin != null && Bukkit.getScheduler() != null) {
            BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (viewer.isOnline() && match.getState() == MatchState.IN_PROGRESS && !isRespawning(viewer)) {
                    spawnShopNpcsFor(viewer);
                }
            }, 2L);
            scheduledTasks.add(task);
        } else {
            spawnShopNpcsFor(viewer);
        }
    }

    private void createLifeBlockHolograms() {
        for (Map.Entry<MatchTeam, BlockVector> entry : teamLifeBlocks.entrySet()) {
            MatchTeam team = entry.getKey();
            BlockVector vec = entry.getValue();
            World world = match.getArena().getBounds().getWorld();
            Location holoLoc = new Location(world, vec.getBlockX() + 0.5D,
                    vec.getBlockY() + LIFE_BLOCK_HOLOGRAM_Y_OFFSET, vec.getBlockZ() + 0.5D);
            MatchHologramHelper.Handle handle = holograms.create(
                    holoLoc,
                    getTeamDisplayName(team) + " &fLife Block",
                    formatLivesLine(team)
            );
            lifeBlockHolograms.put(team, handle);
        }
    }

    private void updateLifeBlockHologram(MatchTeam team) {
        MatchHologramHelper.Handle handle = lifeBlockHolograms.get(team);
        if (handle != null) {
            handle.setLine(1, formatLivesLine(team));
        }
    }

    private String formatLivesLine(MatchTeam team) {
        int lives = getLives(team);
        if (lives <= 0) {
            return "&c&lNo Lives Left";
        }
        if (isLifeBlockOnCooldown(team)) {
            return "&7Respawning... (&b" + lives + "&7)";
        }
        return "&fLives&7: &b&l" + lives;
    }

    private void startMatchTickTask() {
        matchTickTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (match.getState() != MatchState.IN_PROGRESS) {
                    cancel();
                    return;
                }

                int maxDrops = ModeConfig.emeraldRushMaxNearbyDrops();
                for (EmeraldGenerator generator : generators) {
                    generator.tickOneSecond(maxDrops);
                }

                long now = System.currentTimeMillis();
                World world = match.getArena().getBounds().getWorld();
                for (MatchTeam team : match.getTeams()) {
                    Long respawnAt = lifeBlockRespawnAtMillis.get(team);
                    if (respawnAt != null && now >= respawnAt) {
                        lifeBlockRespawnAtMillis.remove(team);
                        if (getLives(team) > 0) {
                            BlockVector vec = teamLifeBlocks.get(team);
                            if (vec != null) {
                                world.getBlockAt(vec.getBlockX(), vec.getBlockY(), vec.getBlockZ())
                                        .setTypeId(Material.EMERALD_BLOCK.getId(), false);
                            }
                        }
                        updateLifeBlockHologram(team);
                    }
                }

                syncShopNpcsForMatch();
            }
        }.runTaskTimer(MicetPvP.getInstance(), 20L, 20L);
    }

    void scanArenaFeatures() {
        Cuboid bounds = match.getArena().getBounds();
        World world = bounds.getWorld();

        List<Block> emeraldBlocks = new ArrayList<>();
        List<Block> goldBlocks = new ArrayList<>();

        for (int x = bounds.getLowerX(); x <= bounds.getUpperX(); x++) {
            for (int y = bounds.getLowerY(); y <= bounds.getUpperY(); y++) {
                for (int z = bounds.getLowerZ(); z <= bounds.getUpperZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    Material type = block.getType();
                    if (type == Material.EMERALD_BLOCK) {
                        emeraldBlocks.add(block);
                    } else if (type == Material.GOLD_BLOCK) {
                        goldBlocks.add(block);
                    }
                }
            }
        }

        // 1) Nearest EMERALD_BLOCK to each team spawn = Life Block
        Set<BlockVector> claimedLifeBlocks = new HashSet<>();
        for (MatchTeam team : match.getTeams()) {
            Location spawn = getTeamSpawn(team);
            Block nearest = findNearestUnclaimed(emeraldBlocks, claimedLifeBlocks, spawn, Double.MAX_VALUE);
            if (nearest != null) {
                BlockVector vec = vectorOf(nearest);
                claimedLifeBlocks.add(vec);
                teamLifeBlocks.put(team, vec);
                lifeBlockOwners.put(vec, team);
            } else if (MicetPvP.getInstance() != null) {
                MicetPvP.getInstance().getLogger().warning("No EMERALD_BLOCK Life Block found for "
                        + getTeamDisplayName(team) + " in EmeraldRush arena " + match.getArena().getSchematic());
            }
        }

        // 2) Remaining EMERALD_BLOCK ONLY = Emerald Generators (ignore EMERALD_ORE decor blocks)
        double centerX = (bounds.getLowerX() + bounds.getUpperX()) * 0.5D;
        double centerZ = (bounds.getLowerZ() + bounds.getUpperZ()) * 0.5D;
        int midInterval = ModeConfig.emeraldRushMidGeneratorSeconds();
        int sideInterval = ModeConfig.emeraldRushSideGeneratorSeconds();

        for (Block genBlock : emeraldBlocks) {
            if (claimedLifeBlocks.contains(vectorOf(genBlock))) {
                continue;
            }
            double dx = (genBlock.getX() + 0.5D) - centerX;
            double dz = (genBlock.getZ() + 0.5D) - centerZ;
            boolean isMid = (dx * dx + dz * dz) <= MID_GENERATOR_MAX_DIST_SQ;
            generators.add(new EmeraldGenerator(genBlock.getLocation(), isMid, isMid ? midInterval : sideInterval));
        }

        // 3) Nearest GOLD_BLOCK within 12 blocks of team spawn = Shop NPC spot (or fallback beside spawn)
        Set<BlockVector> claimedShops = new HashSet<>();
        for (MatchTeam team : match.getTeams()) {
            Location spawn = getTeamSpawn(team);
            Block gold = findNearestUnclaimed(goldBlocks, claimedShops, spawn, SHOP_SCAN_MAX_DIST_SQ);
            Location shopLoc;
            if (gold != null) {
                claimedShops.add(vectorOf(gold));
                shopLoc = gold.getLocation().clone().add(0.5D, 1.0D, 0.5D);
            } else {
                shopLoc = resolveFallbackShopLocation(spawn);
            }
            Vector look = spawn.toVector().subtract(shopLoc.toVector()).setY(0.0D);
            if (look.lengthSquared() > 1.0E-4D) {
                shopLoc.setDirection(look);
            }
            shopLocations.put(team, shopLoc);
        }
    }

    private static Location resolveFallbackShopLocation(Location spawn) {
        BlockFace[] offsets = { BlockFace.EAST, BlockFace.WEST, BlockFace.NORTH, BlockFace.SOUTH };
        for (BlockFace face : offsets) {
            Block candidate = spawn.getBlock().getRelative(face, 2);
            if (candidate.getType() == Material.AIR
                    && candidate.getRelative(BlockFace.UP).getType() == Material.AIR
                    && candidate.getRelative(BlockFace.DOWN).getType().isSolid()) {
                return candidate.getLocation().add(0.5D, 0.0D, 0.5D);
            }
        }
        return spawn.clone().add(1.5D, 0.0D, 0.0D);
    }

    private static Block findNearestUnclaimed(List<Block> candidates, Set<BlockVector> claimed,
                                              Location origin, double maxDistSq) {
        Block nearest = null;
        double best = maxDistSq;
        for (Block block : candidates) {
            if (claimed.contains(vectorOf(block))) {
                continue;
            }
            double distSq = block.getLocation().toVector().distanceSquared(origin.toVector());
            if (distSq < best) {
                best = distSq;
                nearest = block;
            }
        }
        return nearest;
    }

    public void clear() {
        if (matchTickTask != null) {
            matchTickTask.cancel();
            matchTickTask = null;
        }
        for (BukkitTask task : scheduledTasks) {
            if (task != null) {
                task.cancel();
            }
        }
        scheduledTasks.clear();
        for (EmeraldGenerator generator : generators) {
            generator.cleanup();
        }
        for (PacketPlayerNpc npc : shopNpcs.values()) {
            if (npc == null) {
                continue;
            }
            EmeraldRushListener.unregisterShopNpc(npc.getEntityId());
            if (Bukkit.getServer() != null) {
                for (UUID viewerId : new ArrayList<>(shopNpcViewers)) {
                    Player viewer = Bukkit.getPlayer(viewerId);
                    if (viewer != null && viewer.isOnline()) {
                        npc.destroyFor(viewer, PACKET_SENDER);
                    }
                }
            }
        }
        shopNpcs.clear();
        shopNpcViewers.clear();
        ExplosiveCombatHelper.clearMatch(match);
        BridgeEggHelper.clearMatch(match);
        holograms.clearAll();
        lifeBlockHolograms.clear();
        lifeBlockRespawnAtMillis.clear();
        respawning.clear();
        spawnProtectionDeadlines.clear();
        respawnKits.clear();
        armorTiers.clear();
        kills.clear();
        fireballCooldowns.clear();
        pendingDeathDamageEvents.clear();
        pendingDeathVelocities.clear();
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
