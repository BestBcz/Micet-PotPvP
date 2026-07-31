package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.revils.revilspvp.kt.util.Cuboid;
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

    // Controls how far a new block can be from existing solid, non-breakable terrain
    // to still be considered valid placement. Increasing this raises practical tower
    // height from the old 4-block cap to 7 blocks.
    private static final int SEARCH_RADIUS = 6;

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
            if (!match.canBeBroken(event.getBlock())) {
                event.setCancelled(true);
            } else {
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

        if (!canBePlaced(event.getBlock(), match, player)) {
            player.sendMessage(ChatColor.RED + "You can't build here.");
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

        if (!canBePlaced(event.getBlockClicked(), match, player)) {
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
        return match.getBedFightData() != null && match.getBedFightData().isRespawning(player);
    }

    /**
     * Immediately restores the block the client replaced optimistically. A
     * self-teleport used to do this, but teleports also reset player motion and
     * could therefore be abused to cancel knockback or remain airborne.
     */
    private void correctGhostBlock(Player player, BlockState replacedState) {
        player.sendBlockChange(replacedState.getLocation(), replacedState.getType(), replacedState.getRawData());
    }

    private boolean canBePlaced(Block placedBlock, Match match, Player player) {
        if (match.getKitType().isBedFight()) {
            return match.getArena().getBounds().contains(placedBlock)
                    && placedBlock.getY() <= match.getBedFightData().getMaxBuildY(player)
                    && !match.getBedFightData().isSpawnBuildProtected(placedBlock);
        }

        if (match.getKitType().isTopFight()) {
            return match.getArena().getBounds().contains(placedBlock);
        }

        if (match.getKitType().getId().equals("CAVEUHC")) {
            return match.getArena().getBounds().contains(placedBlock);
        }

        for (int x = -SEARCH_RADIUS; x <= SEARCH_RADIUS; x++) {
            for (int y = -SEARCH_RADIUS; y <= SEARCH_RADIUS; y++) {
                for (int z = -SEARCH_RADIUS; z <= SEARCH_RADIUS; z++) {
                    if (x == 0 && y == 0 && z == 0) {
                        continue;
                    }

                    Block current = placedBlock.getRelative(x, y, z);

                    if (current.isEmpty()) {
                        continue;
                    }

                    if (isBlacklistedBlock(current)) {
                        continue;
                    }

                    if (isBorderGlass(current, match)) {
                        continue;
                    }

                    if (!match.canBeBroken(current)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private boolean isBlacklistedBlock(Block block) {
        return block.isLiquid() || block.getType().name().contains("LOG") || block.getType().name().contains("LEAVES");
    }

    private boolean isBorderGlass(Block block, Match match) {
        if (block.getType() != Material.GLASS) {
            return false;
        }

        Cuboid cuboid = match.getArena().getBounds();

        // the reason we do a buffer of 3 blocks here is because sometimes
        // schematics aren't perfectly copied and the glass isn't exactly on the
        // limit of the arena.
        return (getDistanceBetween(block.getX(), cuboid.getLowerX()) <= 3
                || getDistanceBetween(block.getX(), cuboid.getUpperX()) <= 3)
                || (getDistanceBetween(block.getZ(), cuboid.getLowerZ()) <= 3
                        || getDistanceBetween(block.getZ(), cuboid.getUpperZ()) <= 3);
    }

    private int getDistanceBetween(int x, int z) {
        return Math.abs(x - z);
    }

}
