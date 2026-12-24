package eu.bcz.micetpvp.emeraldrush;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.mode.shared.BridgeEggHelper;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerVelocityEvent;

public final class EmeraldRushListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onShopVillagerDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Villager
                && event.getEntity().hasMetadata(EmeraldRushMatchData.SHOP_VILLAGER_META)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCombatProtection(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player && hasCombatProtection((Player) event.getEntity())) {
            event.setCancelled(true);
            if (event instanceof EntityDamageByEntityEvent) {
                Player victim = (Player) event.getEntity();
                Player attacker = PlayerUtils.getDamageSource(((EntityDamageByEntityEvent) event).getDamager());
                if (attacker != null && attacker != victim) {
                    Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(victim);
                    if (match != null && match.getEmeraldRushData() != null
                            && match.getEmeraldRushData().isSpawnProtected(victim)) {
                        attacker.sendMessage(ChatColor.RED + victim.getName() + " has spawn protection.");
                    }
                }
            }
            return;
        }
        if (event instanceof EntityDamageByEntityEvent) {
            Player attacker = PlayerUtils.getDamageSource(((EntityDamageByEntityEvent) event).getDamager());
            if (attacker != null && hasCombatProtection(attacker)) {
                event.setCancelled(true);
            }
        }
    }

    private boolean hasCombatProtection(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getEmeraldRushData() == null) {
            return false;
        }
        EmeraldRushMatchData data = match.getEmeraldRushData();
        return data.isRespawning(player) || data.isSpawnProtected(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(event.getPlayer());
        if (match != null && match.getEmeraldRushData() != null) {
            match.getEmeraldRushData().clearSpawnProtection(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRespawningBlockDamage(BlockDamageEvent event) {
        if (isWaitingForRespawn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRespawningInteract(PlayerInteractEvent event) {
        if (isWaitingForRespawn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onShopVillagerInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager)) {
            return;
        }
        Villager villager = (Villager) event.getRightClicked();
        if (!villager.hasMetadata(EmeraldRushMatchData.SHOP_VILLAGER_META)) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getEmeraldRushData() == null) {
            return;
        }
        EmeraldRushMatchData data = match.getEmeraldRushData();
        if (data.isRespawning(player) || !data.isShopVillager(villager)) {
            return;
        }
        new EmeraldRushShopMenu(match, data).openMenu(player);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getEmeraldRushData() == null) {
            return;
        }
        EmeraldRushMatchData data = match.getEmeraldRushData();

        // Right-clicking own Life Block deposits carried emeralds.
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && match.getState() == MatchState.IN_PROGRESS && !data.isRespawning(player)) {
            MatchTeam owner = data.getLifeBlockOwner(event.getClickedBlock());
            if (owner != null && owner == match.getTeam(player.getUniqueId())) {
                if (data.depositEmeralds(player)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }

        if (!event.hasItem() || event.getItem().getType() != Material.FIREBALL) {
            return;
        }

        event.setCancelled(true);
        if (match.getState() != MatchState.IN_PROGRESS || data.isRespawning(player)) {
            player.updateInventory();
            return;
        }

        ExplosiveCombatHelper.launchFireball(
                match,
                player,
                data.getFireballCooldowns(),
                ModeConfig.fireballCooldownTicks(),
                ExplosiveCombatHelper.ExplosiveProfile.fireball()
        );
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBridgeEggLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Egg) || !(event.getEntity().getShooter() instanceof Player)) {
            return;
        }
        Player shooter = (Player) event.getEntity().getShooter();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(shooter);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getEmeraldRushData() == null) {
            return;
        }
        if (BridgeEggHelper.isBridgeEggItem(shooter.getItemInHand())) {
            BridgeEggHelper.trackEgg(match, shooter, (Egg) event.getEntity(),
                    ModeConfig.emeraldRushBridgeEggMaxBlocks());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTntPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.TNT) {
            return;
        }
        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getEmeraldRushData() == null) {
            return;
        }
        EmeraldRushMatchData data = match.getEmeraldRushData();
        match.unrecordPlacedBlock(event.getBlockPlaced());
        ExplosiveCombatHelper.primeTnt(
                match,
                player,
                event.getBlockPlaced(),
                ExplosiveCombatHelper.ExplosiveProfile.tnt(ModeConfig.fireballTntFuseTicks()),
                data.getHolograms()
        );
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVanillaExplosiveDamage(EntityDamageByEntityEvent event) {
        ExplosiveCombatHelper.TrackedExplosive tracked = ExplosiveCombatHelper.getTracked(event.getDamager());
        if (tracked != null && tracked.getMatch().getEmeraldRushData() != null) {
            ExplosiveCombatHelper.cancelVanillaExplosiveDamage(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        ExplosiveCombatHelper.TrackedExplosive tracked = ExplosiveCombatHelper.getTracked(event.getEntity());
        if (tracked == null || tracked.getMatch().getEmeraldRushData() == null) {
            return;
        }
        EmeraldRushMatchData data = tracked.getMatch().getEmeraldRushData();
        ExplosiveCombatHelper.handleExplosion(
                event,
                data::canExplosionBreak,
                p -> !data.isRespawning(p) && !data.isSpawnProtected(p)
        );
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLifeBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getEmeraldRushData() == null) {
            return;
        }

        Block block = event.getBlock();
        EmeraldRushMatchData data = match.getEmeraldRushData();
        MatchTeam owner = data.getLifeBlockOwner(block);
        if (owner == null) {
            return;
        }

        event.setCancelled(true);
        MatchTeam breakerTeam = match.getTeam(player.getUniqueId());
        if (owner == breakerTeam) {
            player.sendMessage(ChatColor.RED + "You cannot break your own Life Block.");
            return;
        }
        data.destroyLifeBlock(player, owner);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getEmeraldRushData() == null) {
            return;
        }

        EmeraldRushMatchData data = match.getEmeraldRushData();
        if (data.isRespawning(player) || data.isSpawnProtected(player)) {
            event.setCancelled(true);
            match.getLastDamagers().remove(player.getUniqueId());
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            return;
        }

        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null || data.isFinalLife(team) || event.getFinalDamage() < player.getHealth()) {
            return;
        }

        Player killer = null;
        if (event instanceof EntityDamageByEntityEvent) {
            killer = PlayerUtils.getDamageSource(((EntityDamageByEntityEvent) event).getDamager());
        }

        if (!data.prepareNonFinalDeath(player, killer, event)) {
            event.setCancelled(true);
            return;
        }

        player.setHealth(player.getMaxHealth());
        event.setDamage(1.0D);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPendingDeathVelocity(PlayerVelocityEvent event) {
        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match != null && match.getEmeraldRushData() != null) {
            match.getEmeraldRushData().capturePendingDeathVelocity(player, event.getVelocity());
        }
    }

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        EmeraldRushMatchData data = event.getMatch().getEmeraldRushData();
        if (data != null) {
            data.preparePlayersAtStart();
        }
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        clear(event.getMatch());
    }

    @EventHandler
    public void onMatchTerminate(MatchTerminateEvent event) {
        clear(event.getMatch());
    }

    private void clear(Match match) {
        if (match.getEmeraldRushData() != null) {
            match.getEmeraldRushData().clear();
        }
    }

    private boolean isWaitingForRespawn(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        return match != null && match.getEmeraldRushData() != null
                && match.getEmeraldRushData().isRespawning(player);
    }
}
