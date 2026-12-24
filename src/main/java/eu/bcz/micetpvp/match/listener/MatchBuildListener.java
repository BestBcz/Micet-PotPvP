package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.inventory.ItemStack;

public final class MatchBuildListener implements Listener {


    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (!matchHandler.isPlayingMatch(player)) {
            // BasicPreventionListener handles this
            return;
        }

        Match match = matchHandler.getMatchPlaying(player);

        if (isWaitingForBedFightRespawn(match, player)) {
            event.setCancelled(true);
            return;
        }

        if (!match.allowsBuilding() || match.getState() != MatchState.IN_PROGRESS) {
            event.setCancelled(true);
        } else {
            if (!eu.bcz.micetpvp.match.MatchBuildRules.canBreak(match, player, event.getBlock())) {
                event.setCancelled(true);
            } else {
                match.navigationChanged();
                if (match.getTopFightData() != null) {
                    match.getTopFightData().getDecayTracker().cancelBlock(event.getBlock());
                    match.unrecordPlacedBlock(event.getBlock());
                } else if (match.getBlockFightData() != null) {
                    match.unrecordPlacedBlock(event.getBlock());
                }
                if (match.getKitType().getId().equals("SPLEEF") &&
                        event.getBlock().getType() == Material.SNOW_BLOCK &&
                        player.getItemInHand().getType().name().contains("SPADE")) {
                    player.getInventory().addItem(new ItemStack(Material.SNOW_BALL, 1));
                    player.updateInventory();
                }
            }
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (!matchHandler.isPlayingMatch(player)) {
            // BasicPreventionListener handles this
            return;
        }

        Match match = matchHandler.getMatchPlaying(player);

        if (isWaitingForBedFightRespawn(match, player)) {
            event.setCancelled(true);
            return;
        }

        if (!match.allowsBuilding()) {
            event.setCancelled(true);
            return;
        }

        if (match.getState() != MatchState.IN_PROGRESS) {
            event.setCancelled(true);
            return;
        }

        if (!eu.bcz.micetpvp.match.MatchBuildRules.canPlace(match, player, event.getBlock())) {
            player.sendMessage(ChatColor.RED + (isAboveBuildLimit(match, player, event.getBlock())
                    ? "You can't place at build limit!"
                    : "You can't build here."));
            event.setCancelled(true);
            correctGhostBlock(player, event.getBlockReplacedState());
            return;
        }

        // apparently this is a problem
        if (event.getPlayer().getItemInHand().getType() == Material.FLINT_AND_STEEL
                && event.getBlockAgainst().getType() == Material.GLASS) {
            event.setCancelled(true);
            return;
        }

        match.recordPlacedBlock(event.getBlock());
        if (match.getTopFightData() != null) {
            match.getTopFightData().getDecayTracker().trackBlock(event.getBlock(), player.getUniqueId());
        }
    }

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (!matchHandler.isPlayingMatch(player)) {
            return;
        }

        Match match = matchHandler.getMatchPlaying(player);

        if (isWaitingForBedFightRespawn(match, player)) {
            event.setCancelled(true);
            return;
        }

        if (!match.allowsBuilding() || match.getState() != MatchState.IN_PROGRESS) {
            event.setCancelled(true);
            return;
        }

        if (!eu.bcz.micetpvp.match.MatchBuildRules.canPlace(match, player, event.getBlockClicked())) {
            player.sendMessage(ChatColor.RED + "You can't build here.");
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockForm(BlockFormEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        for (Match match : matchHandler.getHostedMatches()) {
            if (!match.getArena().getBounds().contains(event.getBlock()) || !match.allowsBuilding()) {
                continue;
            }

            match.recordPlacedBlock(event.getBlock());
            break;
        }
    }

    private boolean isWaitingForBedFightRespawn(Match match, Player player) {
        return (match.getBedFightData() != null && match.getBedFightData().isRespawning(player))
                || (match.getFireballFightData() != null && match.getFireballFightData().isRespawning(player))
                || (match.getEmeraldRushData() != null && match.getEmeraldRushData().isRespawning(player));
    }

    private boolean isAboveBuildLimit(Match match, Player player, Block block) {
        if (match.getFireballFightData() != null) {
            return block.getY() > match.getFireballFightData().getMaxBuildY(player);
        }
        if (match.getBedFightData() != null) {
            return block.getY() > match.getBedFightData().getMaxBuildY(player);
        }
        if (match.getBlockFightData() != null) {
            return block.getY() > match.getBlockFightData().getMaxBuildY(player);
        }
        if (match.getEmeraldRushData() != null) {
            return block.getY() > match.getEmeraldRushData().getMaxBuildY(player);
        }
        return false;
    }

    /**
     * Immediately restores the block the client replaced optimistically. A
     * self-teleport used to do this, but teleports also reset player motion and
     * could therefore be abused to cancel knockback or remain airborne.
     */
    private void correctGhostBlock(Player player, BlockState replacedState) {
        player.sendBlockChange(replacedState.getLocation(), replacedState.getType(), replacedState.getRawData());
    }

}
