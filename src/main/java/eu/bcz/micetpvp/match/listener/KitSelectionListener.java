package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.kit.KitHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.pvpclasses.PvPClasses;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class KitSelectionListener implements Listener {

    /**
     * Give players their kits when their match countdown starts
     */
    @EventHandler
    public void onMatchCountdownStart(MatchCountdownStartEvent event) {
        KitHandler kitHandler = MicetPvP.getInstance().getKitHandler();
        Match match = event.getMatch();
        KitType kitType = match.getKitType();

        if (kitType.getId().equals("SUMO")) return; // no kits for sumo

        for (Player player : Bukkit.getOnlinePlayers()) {
            MatchTeam team = match.getTeam(player.getUniqueId());

            if (team == null) {
                continue;
            }

            List<Kit> customKits = kitHandler.getKits(player, kitType);
            ItemStack defaultKitItem = Kit.ofDefaultKit(kitType).createSelectionItem();

            if (kitType.equals(KitType.teamFight)) {
                KitType bard = KitType.byId("BARD_HCF");
                KitType diamond = KitType.byId("DIAMOND_HCF");
                KitType archer = KitType.byId("ARCHER_HCF");

                Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);

                if (party == null) {
                    Kit.ofDefaultKit(diamond).apply(player);
                } else {
                    PvPClasses kit = party.getKits().getOrDefault(player.getUniqueId(), PvPClasses.DIAMOND);

                    if (kit == null || kit == PvPClasses.DIAMOND) {
                        Kit.ofDefaultKit(diamond).apply(player);
                    } else if (kit == PvPClasses.BARD) {
                        Kit.ofDefaultKit(bard).apply(player);
                    } else {
                        Kit.ofDefaultKit(archer).apply(player);
                    }

                }

            } else {
                // if they have no kits saved place default in 0, otherwise
                // the default goes in 9 and they get custom kits from 1-4
                if (customKits.isEmpty()) {
                    player.getInventory().setItem(0, defaultKitItem);
                } else {
                    for (Kit customKit : customKits) {
                        // subtract one to convert from 1-indexed kts to 0-indexed inventories
                        player.getInventory().setItem(customKit.getSlot() - 1, customKit.createSelectionItem());
                    }

                    player.getInventory().setItem(8, defaultKitItem);
                }
            }


            player.updateInventory();
        }
    }

    /**
     * Don't let players drop their kit selection books via the Q key
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(event.getPlayer());

        if (match == null) {
            return;
        }

        KitHandler kitHandler = MicetPvP.getInstance().getKitHandler();
        ItemStack droppedItem = event.getItemDrop().getItemStack();
        KitType kitType = match.getKitType();

        for (Kit kit : kitHandler.getKits(event.getPlayer(), kitType)) {
            if (kit.isSelectionItem(droppedItem)) {
                event.setCancelled(true);
                return;
            }
        }

        Kit defaultKit = Kit.ofDefaultKit(kitType);

        if (defaultKit.isSelectionItem(droppedItem)) {
            event.setCancelled(true);
        }
    }

    /**
     * Don't let players drop their kit selection items via death
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(event.getEntity());

        if (match == null) {
            return;
        }

        KitHandler kitHandler = MicetPvP.getInstance().getKitHandler();
        KitType kitType = match.getKitType();

        for (Kit kit : kitHandler.getKits(event.getEntity(), kitType)) {
            event.getDrops().remove(kit.createSelectionItem());
        }

        event.getDrops().remove(Kit.ofDefaultKit(kitType).createSelectionItem());
    }

    /**
     * Give players their kits upon right click
     */
    // no ignoreCancelled = true because right click on air
    // events are by default cancelled (wtf Bukkit)
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!event.hasItem() || !event.getAction().name().contains("RIGHT_")) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(event.getPlayer());

        if (match == null) {
            return;
        }

        KitHandler kitHandler = MicetPvP.getInstance().getKitHandler();
        ItemStack clickedItem = event.getItem();
        KitType kitType = match.getKitType();
        Player player = event.getPlayer();

        for (Kit kit : kitHandler.getKits(player, kitType)) {
            if (kit.isSelectionItem(clickedItem)) {
                kit.apply(player);
                if (match.getBedFightData() != null) {
                    match.getBedFightData().setRespawnKit(player, kit);
                    match.getBedFightData().applyTeamColors(player);
                }
                if (match.getTopFightData() != null) {
                    match.getTopFightData().setSelectedKit(player, kit);
                    match.getTopFightData().applyTeamWoolColor(player);
                }
                if (match.getFireballFightData() != null) {
                    match.getFireballFightData().setRespawnKit(player, kit);
                    match.getFireballFightData().applyTeamColors(player);
                }
                if (match.getBlockFightData() != null) {
                    match.getBlockFightData().setSelectedKit(player, kit);
                    match.getBlockFightData().applyTeamColors(player);
                }
                if (match.getEmeraldRushData() != null) {
                    match.getEmeraldRushData().setRespawnKit(player, kit);
                    match.getEmeraldRushData().applyTeamColors(player);
                    match.getEmeraldRushData().applyArmorTier(player);
                }
                if (match.getSkyWarsData() != null) {
                    match.getSkyWarsData().setSelectedKit(player, kit);
                }
                player.sendMessage(ChatColor.WHITE + "You equipped your \"" + ChatColor.AQUA + kit.getName() + "\" " +ChatColor.AQUA + kitType.getDisplayName() + ChatColor.WHITE + " kit.");
                return;
            }
        }

        Kit defaultKit = Kit.ofDefaultKit(kitType);

        if (defaultKit.isSelectionItem(clickedItem)) {
            defaultKit.apply(player);
            if (match.getBedFightData() != null) {
                match.getBedFightData().setRespawnKit(player, defaultKit);
                match.getBedFightData().applyTeamColors(player);
            }
            if (match.getTopFightData() != null) {
                match.getTopFightData().setSelectedKit(player, defaultKit);
                match.getTopFightData().applyTeamWoolColor(player);
            }
            if (match.getFireballFightData() != null) {
                match.getFireballFightData().setRespawnKit(player, defaultKit);
                match.getFireballFightData().applyTeamColors(player);
            }
            if (match.getBlockFightData() != null) {
                match.getBlockFightData().setSelectedKit(player, defaultKit);
                match.getBlockFightData().applyTeamColors(player);
            }
            if (match.getEmeraldRushData() != null) {
                match.getEmeraldRushData().setRespawnKit(player, defaultKit);
                match.getEmeraldRushData().applyTeamColors(player);
                match.getEmeraldRushData().applyArmorTier(player);
            }
            if (match.getSkyWarsData() != null) {
                match.getSkyWarsData().setSelectedKit(player, defaultKit);
            }
            player.sendMessage(ChatColor.WHITE + "You equipped the default kit for " + ChatColor.AQUA + kitType.getDisplayName() + ChatColor.WHITE + ".");
        }

    }

}
