package eu.bcz.micetpvp.lobby;

import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.party.PartyItems;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.kit.KitItems;
import eu.bcz.micetpvp.kit.menu.editkit.EditKitMenu;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.rematch.RematchHandler;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class LobbyUtils {

    // R3 takes its first inventory snapshot immediately after PlayerJoinEvent.
    static void initializeHotbar(Player player) {
        MicetPvP plugin = MicetPvP.getInstance();
        LobbyHandler lobby = plugin.getLobbyHandler();
        if (!lobby.isInLobby(player)) return;
        resetInventory(player);

        // A late join handler can clear the inventory or refresh the client world.
        // Only repair an empty inventory in the same live lobby session.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (Bukkit.getPlayer(player.getUniqueId()) != player || !player.isOnline() || player.isDead()
                    || !lobby.isInLobby(player) || player.getGameMode() != GameMode.SURVIVAL
                    || player.hasMetadata("Build") || Menu.getCurrentlyOpenedMenus().containsKey(player.getName())
                    || player.getOpenInventory().getType() != InventoryType.CRAFTING) return;
            PlayerInventory inventory = player.getInventory();
            if (empty(inventory.getContents()) && empty(inventory.getArmorContents())) {
                resetInventory(player);
            } else {
                player.updateInventory();
            }
        }, 20L);
    }

    private static boolean empty(ItemStack[] items) {
        for (ItemStack item : items) {
            if (item != null && item.getType() != Material.AIR) return false;
        }
        return true;
    }

    public static void resetInventory(Player player) {
        // prevents players with the kit editor from having their
        // inventory updated (kit items go into their inventory)
        // also, admins in GM don't get invs updated (to prevent annoying those editing
        // kits)
        if (Menu.getCurrentlyOpenedMenus().get(player.getName()) instanceof EditKitMenu
                || player.getGameMode() == GameMode.CREATIVE) {
            return;
        }

        if (eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().isBotInMatch(player.getUniqueId())) return;
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        PlayerInventory inventory = player.getInventory();

        inventory.clear();
        inventory.setArmorContents(null);

        if (partyHandler.hasParty(player)) {
            renderPartyItems(player, inventory, partyHandler.getParty(player));
        } else {
            renderSoloItems(player, inventory);
        }

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);
    }

    private void renderPartyItems(Player player, PlayerInventory inventory, Party party) {
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();

        if (party.isLeader(player.getUniqueId())) {
            if (!queueHandler.isQueued(party)) {
                inventory.setItem(0, PartyItems.PARTY_MATCHES_ITEM);
                inventory.setItem(1, PartyItems.PARTY_EVENTS_ITEM);
            }
        }

        if (eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().hasReplay(player)) {
            inventory.setItem(2, QueueItems.REQUEUE_ITEM.clone());
        }

        inventory.setItem(4, PartyItems.icon(party));
        inventory.setItem(6, PartyItems.OTHER_PARTIES_ITEM);
        inventory.setItem(7, KitItems.OPEN_EDITOR_ITEM);
        inventory.setItem(8, PartyItems.LEAVE_PARTY_ITEM);
    }

    private void renderSoloItems(Player player, PlayerInventory inventory) {
        RematchHandler rematchHandler = MicetPvP.getInstance().getRematchHandler();
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();

        boolean specMode = lobbyHandler.isInSpectatorMode(player);
        boolean followingSomeone = followHandler.getFollowing(player).isPresent();

        player.setAllowFlight(player.getGameMode() == GameMode.CREATIVE || specMode);

        if (specMode || followingSomeone) {
            inventory.setItem(1, LobbyItems.SPECTATE_MENU_ITEM);
            inventory.setItem(0, LobbyItems.SPECTATE_RANDOM_ITEM);
            inventory.setItem(8, LobbyItems.DISABLE_SPEC_MODE_ITEM);

            if (followingSomeone) {
                inventory.setItem(8, LobbyItems.UNFOLLOW_ITEM);
            }
        } else {
            inventory.setItem(3, rematchHandler.getButtonState(player).createItem());

            if (queueHandler.isQueuedRanked(player.getUniqueId())) {
                inventory.setItem(0, QueueItems.QUEUE_INVITE_ITEM);
                inventory.setItem(4, QueueItems.LEAVE_SOLO_RANKED_QUEUE_ITEM);
            } else if (queueHandler.isQueuedUnranked(player.getUniqueId())) {
                inventory.setItem(0, QueueItems.QUEUE_INVITE_ITEM);
                inventory.setItem(4, QueueItems.LEAVE_SOLO_UNRANKED_QUEUE_ITEM);
            } else {
                inventory.setItem(0, QueueItems.JOIN_SOLO_UNRANKED_QUEUE_ITEM);
                inventory.setItem(1, QueueItems.JOIN_SOLO_RANKED_QUEUE_ITEM);
                inventory.setItem(4, LobbyItems.MANAGE_ITEM);
                if (eu.bcz.micetpvp.Micet.listener.MatchRequeueListener.hasRequeueData(player.getUniqueId())) {
                    inventory.setItem(2, QueueItems.REQUEUE_ITEM);
                } else {
                    inventory.setItem(4, LobbyItems.MANAGE_ITEM);
                }
                // inventory.setItem(6, LobbyItems.PLAYER_STATISTICS);
                // inventory.setItem(9, LobbyItems.PLAYER_SETTINGS);
                // inventory.setItem(8, KitItems.OPEN_EDITOR_ITEM);
                inventory.setItem(7, LobbyItems.MICET_MENU);
                inventory.setItem(8, LobbyItems.MICET_SETTINGS);
            }
        }
    }
}
