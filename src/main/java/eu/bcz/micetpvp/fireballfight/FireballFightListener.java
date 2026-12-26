package eu.bcz.micetpvp.fireballfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.mode.shared.ModeConfig;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import net.hylist.HylistSpigot;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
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
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.server.PluginDisableEvent;

public final class FireballFightListener implements Listener {
    private final FireballLookSync lookSync = new FireballLookSync();

    public FireballFightListener() {
        HylistSpigot.INSTANCE.addPacketHandler(lookSync);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() == MicetPvP.getInstance()) {
            HylistSpigot.INSTANCE.getPacketHandlers().remove(lookSync);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        lookSync.cancel(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlotChange(PlayerItemHeldEvent event) {
        if (event.getPreviousSlot() != event.getNewSlot()) {
            lookSync.cancel(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCombatProtection(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player && hasCombatProtection((Player) event.getEntity())) {
            event.setCancelled(true);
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
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getFireballFightData() == null) {
            return false;
        }
        FireballFightMatchData data = match.getFireballFightData();
        return data.isRespawning(player) || data.isSpawnProtected(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        lookSync.cancel(event.getPlayer());
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(event.getPlayer());
        if (match != null && match.getFireballFightData() != null) {
            match.getFireballFightData().handlePlayerQuit(event.getPlayer());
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

    @EventHandler(priority = EventPriority.NORMAL)
    public void onFireballRightClick(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!event.hasItem() || event.getItem().getType() != Material.FIREBALL) {
            return;
        }

        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getFireballFightData() == null) {
            return;
        }

        event.setCancelled(true);
        FireballFightMatchData data = match.getFireballFightData();
        if (match.getState() != MatchState.IN_PROGRESS || data.isRespawning(player)) {
            player.updateInventory();
            return;
        }

        int cooldown = ModeConfig.fireballCooldownTicks();
        if (ExplosiveCombatHelper.isOnFireballCooldown(data.getFireballCooldowns(), player.getUniqueId(),
                cooldown, System.currentTimeMillis())) {
            return;
        }
        lookSync.queue(player, eye -> {
            if (match.getState() == MatchState.IN_PROGRESS && !data.isRespawning(player)
                    && MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player) == match) {
                ExplosiveCombatHelper.launchFireball(match, player, data.getFireballCooldowns(),
                        cooldown, ExplosiveCombatHelper.ExplosiveProfile.fireball(), eye);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTntPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.TNT) {
            return;
        }
        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getFireballFightData() == null) {
            return;
        }

        FireballFightMatchData data = match.getFireballFightData();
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
        if (tracked != null && tracked.getMatch().getFireballFightData() != null) {
            ExplosiveCombatHelper.cancelVanillaExplosiveDamage(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        ExplosiveCombatHelper.TrackedExplosive tracked = ExplosiveCombatHelper.getTracked(event.getEntity());
        if (tracked == null || tracked.getMatch().getFireballFightData() == null) {
            return;
        }
        FireballFightMatchData data = tracked.getMatch().getFireballFightData();
        ExplosiveCombatHelper.handleExplosion(
                event,
                data::canExplosionBreak,
                p -> !data.isRespawning(p) && !data.isSpawnProtected(p)
        );
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getFireballFightData() == null) {
            return;
        }

        FireballFightMatchData data = match.getFireballFightData();
        if (data.isRespawning(player) || data.isSpawnProtected(player)) {
            event.setCancelled(true);
            match.getLastDamagers().remove(player.getUniqueId());
            return;
        }

        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            return;
        }

        MatchTeam team = match.getTeam(player.getUniqueId());
        if (team == null || !data.isBedAlive(team) || event.getFinalDamage() < player.getHealth()) {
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
        if (match != null && match.getFireballFightData() != null) {
            match.getFireballFightData().capturePendingDeathVelocity(player, event.getVelocity());
        }
    }

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        FireballFightMatchData data = event.getMatch().getFireballFightData();
        if (data != null) {
            data.preparePlayersAtStart();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBedBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(player);

        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getFireballFightData() == null) {
            return;
        }

        Block block = event.getBlock();
        if (block.getType() != Material.BED_BLOCK) {
            return;
        }

        FireballFightMatchData data = match.getFireballFightData();
        MatchTeam owner = data.getBedOwner(block);
        if (owner == null) {
            event.setCancelled(true);
            return;
        }

        MatchTeam breakerTeam = match.getTeam(player.getUniqueId());
        if (owner == breakerTeam) {
            player.sendMessage(ChatColor.RED + "You cannot break your own bed.");
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);
        data.destroyBed(player, owner);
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
        if (match.getFireballFightData() != null) {
            match.getFireballFightData().clear();
        }
    }

    private boolean isWaitingForRespawn(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        return match != null && match.getFireballFightData() != null
                && match.getFireballFightData().isRespawning(player);
    }
}
