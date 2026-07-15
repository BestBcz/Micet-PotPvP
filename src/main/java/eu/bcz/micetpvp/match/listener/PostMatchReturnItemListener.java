package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.PostMatchItems;
import eu.bcz.micetpvp.util.ItemListener;
import org.bukkit.entity.Player;

public final class PostMatchReturnItemListener extends ItemListener {

    private final MatchHandler matchHandler;

    public PostMatchReturnItemListener(MatchHandler matchHandler) {
        this.matchHandler = matchHandler;
        addHandler(PostMatchItems.RETURN_TO_LOBBY_ITEM, this::returnToLobby);
    }

    private void returnToLobby(Player player) {
        Match match = matchHandler.getMatchPlayingOrSpectating(player);

        if (match == null || !match.returnPostMatchPlayerToLobby(player)) {
            PostMatchItems.clearReturnToLobbyItem(player);
            player.updateInventory();
        }
    }
}
