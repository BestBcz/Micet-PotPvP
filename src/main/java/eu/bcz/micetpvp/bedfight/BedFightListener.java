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
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public final class BedFightListener implements Listener {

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

        // Do not replace lethal hits with a simulated death. Let NMS keep the
        // real entity so vanilla knockback, environmental motion and fire
        // rendering remain intact; PlayerDeathEvent starts the respawn flow.
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onNonFinalDeathDrops(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        if (match == null || match.getBedFightData() == null) {
            return;
        }

        BedFightMatchData data = match.getBedFightData();
        MatchTeam team = match.getPreviousTeam(player.getUniqueId());
        if (!data.isRespawning(player) && !data.isBedAlive(team)) {
            return;
        }

        // CraftEventFactory spawns event.getDrops() immediately after all death
        // listeners return. MONITOR is the final guard before that loop.
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onGuardedWoodenSwordSpawn(ItemSpawnEvent event) {
        Item item = event.getEntity();
        if (item.getItemStack().getType() != Material.WOOD_SWORD) {
            return;
        }

        for (Match match : MicetPvP.getInstance().getMatchHandler().getHostedMatches()) {
            BedFightMatchData data = match.getBedFightData();
            if (data == null || !data.isGuardedWoodenSwordDrop(item.getLocation())) {
                continue;
            }

            event.setCancelled(true);
            // A later MONITOR listener should not mutate cancellation state, but
            // remove once more next tick so the guarantee survives such plugins.
            org.bukkit.Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> {
                if (item.isValid()) {
                    item.remove();
                }
            });
            return;
        }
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
