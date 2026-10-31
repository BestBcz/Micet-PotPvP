package eu.bcz.micetpvp.bedfight;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import eu.revils.revilspvp.kt.util.PlayerUtils;

public final class BedFightListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCombatProtection(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player && hasCombatProtection((Player) event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent) {
            Player attacker = PlayerUtils.getDamageSource(((EntityDamageByEntityEvent) event).getDamager());
            if (attacker != null && hasCombatProtection(attacker)) event.setCancelled(true);
        }
    }

    private boolean hasCombatProtection(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getBedFightData() == null) return false;
        BedFightMatchData data = match.getBedFightData();
        return data.isRespawning(player) || data.isSpawnProtected(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(event.getPlayer());
        if (match != null && match.getBedFightData() != null) {
            match.getBedFightData().clearSpawnProtection(event.getPlayer());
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

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getBedFightData() == null) {
            return;
        }

        BedFightMatchData data = match.getBedFightData();
        if (data.isRespawning(player) || data.isSpawnProtected(player)) {
            event.setCancelled(true);
            match.getLastDamagers().remove(player.getUniqueId());
            return;
        }

        // BedFight has no fall damage; MatchGeneralListener cancels it at the
        // same priority, so it must never be interpreted as a lethal hit here.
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

        // Preserve the low-latency fake-death flow, but still let NMS calculate
        // this hit's configured knockback. The resulting velocity is captured
        // below and applied to the packet corpse on the following tick.
        player.setHealth(player.getMaxHealth());
        event.setDamage(1.0D);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPendingDeathVelocity(PlayerVelocityEvent event) {
        Player player = event.getPlayer();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null || match.getBedFightData() == null) {
            return;
        }

        match.getBedFightData().capturePendingDeathVelocity(player, event.getVelocity());
    }

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        BedFightMatchData data = event.getMatch().getBedFightData();
        if (data != null) {
            data.preparePlayersAtStart();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBedBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(player);

        if (match == null || match.getState() != MatchState.IN_PROGRESS || match.getBedFightData() == null) {
            return;
        }

        Block block = event.getBlock();
        if (block.getType() != Material.BED_BLOCK) {
            return;
        }

        BedFightMatchData data = match.getBedFightData();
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

        // Cancel the normal break and remove both halves manually so no bed item drops.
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
        if (match.getBedFightData() != null) {
            match.getBedFightData().clear();
        }
    }

    private boolean isWaitingForRespawn(Player player) {
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        return match != null && match.getBedFightData() != null && match.getBedFightData().isRespawning(player);
    }
}
