package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.lobby.LobbyItems;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.match.SpectatorItems;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class MatchUtils {

    public static void resetInventory(Player player) {
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        Match match = matchHandler.getMatchSpectating(player);

        // because we lookup their match with getMatchSpectating this will also
        // return for players fighting in matches
        if (match == null) {
            return;
        }

        PlayerInventory inventory = player.getInventory();

        inventory.clear();
        inventory.setArmorContents(null);

        // A BedFight participant waiting for their three-second respawn uses the
        // spectator state for flight/visibility only. They must not receive the
        // normal spectator menu, visibility toggle, or return-to-lobby items.
        if (match.getBedFightData() != null && match.getBedFightData().isRespawning(player)) {
            Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);
            return;
        }

        // don't give players who die (and cause the match to end)
        // a fire item, they'll be sent back to the lobby in a few seconds anyway
        if (match.getState() != MatchState.ENDING) {
            // fill inventory with spectator items
            if (settingHandler.getSetting(player, Setting.VIEW_OTHER_SPECTATORS)) {
                inventory.setItem(7, SpectatorItems.HIDE_SPECTATORS_ITEM);
            } else {
                inventory.setItem(7, SpectatorItems.SHOW_SPECTATORS_ITEM);
            }

            if (match.getContext().isTournamentMatch()) {
                inventory.setItem(0, SpectatorItems.TOURNAMENT_NEXT_MATCH_ITEM);
                inventory.setItem(1, SpectatorItems.TOURNAMENT_MATCH_MENU_ITEM);
                inventory.setItem(8, SpectatorItems.RETURN_TO_LOBBY_ITEM);
            } else if (partyHandler.hasParty(player)) {
                inventory.setItem(8, SpectatorItems.LEAVE_PARTY_ITEM);
            } else {
                inventory.setItem(8, SpectatorItems.RETURN_TO_LOBBY_ITEM);

                if (!followHandler.getFollowing(player).isPresent()) {
                    inventory.setItem(1, LobbyItems.SPECTATE_MENU_ITEM);
                }
            }
        }

        if (match.getState() == MatchState.ENDING && match.getContext().isPartyReplayable())
            eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().refresh(player);
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), player::updateInventory, 1L);
    }

}
