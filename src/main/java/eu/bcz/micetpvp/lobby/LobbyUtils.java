package eu.bcz.micetpvp.lobby;

import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.party.PartyItems;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.kit.KitItems;
import eu.bcz.micetpvp.kit.menu.editkit.EditKitMenu;
import eu.bcz.micetpvp.morpheus.EventItems;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.rematch.RematchData;
import eu.bcz.micetpvp.rematch.RematchHandler;
import eu.bcz.micetpvp.rematch.RematchItems;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class LobbyUtils {

    public static void resetInventory(Player player) {
        // prevents players with the kit editor from having their
        // inventory updated (kit items go into their inventory)
        // also, admins in GM don't get invs updated (to prevent annoying those editing
        // kits)
        if (Menu.getCurrentlyOpenedMenus().get(player.getName()) instanceof EditKitMenu
                || player.getGameMode() == GameMode.CREATIVE) {
            return;
        }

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
            int partySize = party.getMembers().size();

            if (partySize == 100) {
                if (!queueHandler.isQueuedUnranked(party)) {
                    inventory.setItem(1, QueueItems.JOIN_PARTY_UNRANKED_QUEUE_ITEM);
                    inventory.setItem(3, PartyItems.ASSIGN_CLASSES);
                } else {
                    inventory.setItem(1, QueueItems.LEAVE_PARTY_UNRANKED_QUEUE_ITEM);
                }

                if (!queueHandler.isQueuedRanked(party)) {
                    inventory.setItem(2, QueueItems.JOIN_PARTY_RANKED_QUEUE_ITEM);
                    inventory.setItem(3, PartyItems.ASSIGN_CLASSES);
                } else {
                    inventory.setItem(2, QueueItems.LEAVE_PARTY_RANKED_QUEUE_ITEM);
                }
            } else if (partySize >= 2 && !queueHandler.isQueued(party)) {
                inventory.setItem(1, PartyItems.START_TEAM_SPLIT_ITEM);
                inventory.setItem(2, PartyItems.START_FFA_ITEM);
                inventory.setItem(3, PartyItems.ASSIGN_CLASSES);
            }

        } else {
            int partySize = party.getMembers().size();
            if (partySize >= 2) {
                inventory.setItem(1, PartyItems.ASSIGN_CLASSES);
            }
        }

        inventory.setItem(0, PartyItems.icon(party));
        inventory.setItem(6, PartyItems.OTHER_PARTIES_ITEM);
        inventory.setItem(7, KitItems.OPEN_EDITOR_ITEM);
        inventory.setItem(8, PartyItems.LEAVE_PARTY_ITEM);
    }

    private void renderSoloItems(Player player, PlayerInventory inventory) {
        RematchHandler rematchHandler = MicetPvP.getInstance().getRematchHandler();
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();
        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();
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
            RematchData rematchData = rematchHandler.getRematchData(player);

            if (rematchData != null) {
                Player target = Bukkit.getPlayer(rematchData.getTarget());

                if (rematchData.isSentRequest()) {
                    inventory.setItem(3, RematchItems.SENT_REMATCH_ITEM);
                } else if (rematchData.isReceivedRequest()) {
                    inventory.setItem(3, RematchItems.ACCEPT_REMATCH_ITEM);
                } else if (target != null && duelHandler.findInvite(player, target) != null) {
                    inventory.setItem(3, RematchItems.SENT_REMATCH_ITEM);
                } else if (target != null && duelHandler.findInvite(target, player) != null) {
                    inventory.setItem(3, RematchItems.ACCEPT_REMATCH_ITEM);
                } else {
                    inventory.setItem(3, RematchItems.REQUEST_REMATCH_ITEM);
                }
            }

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

                ItemStack eventItem = EventItems.getEventItem();

                if (eventItem != null) {
                    inventory.setItem(6, eventItem);
                }
            }
        }
    }
}
