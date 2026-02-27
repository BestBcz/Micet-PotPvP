package eu.bcz.micetpvp.kit.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kit.KitItems;
import eu.bcz.micetpvp.kit.menu.kits.KitsMenu;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.util.ItemListener;

public final class KitItemListener extends ItemListener {

    public KitItemListener() {
        addHandler(KitItems.OPEN_EDITOR_ITEM, player -> {
            LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();

            if (lobbyHandler.isInLobby(player)) {
                new SelectKitTypeMenu(kitType -> {
                    new KitsMenu(kitType).openMenu(player);
                }, "Select a kit to edit...").openMenu(player);
            }
        });
    }

}