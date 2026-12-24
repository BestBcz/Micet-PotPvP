package eu.bcz.micetpvp.party.menu.otherparties;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.pagination.PaginatedMenu;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class OtherPartiesMenu extends PaginatedMenu {

    public OtherPartiesMenu() {
        setPlaceholder(true);
        setAutoUpdate(true);
    }

    @Override
    public String getPrePaginatedTitle(Player player) {
        return MenuText.text(player, "ui.other-parties");
    }

    @Override
    public Map<Integer, Button> getAllPagesButtons(Player player) {
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();

        Map<Integer, Button> buttons = new HashMap<>();
        List<Party> parties = new ArrayList<>(partyHandler.getParties());
        int index = 0;

        parties.sort(Comparator.comparing(p -> p.getMembers().size()));

        for (Party party : parties) {
            if (party.isMember(player.getUniqueId())) {
                continue;
            }

            Player leader = Bukkit.getPlayer(party.getLeader());
            if (leader == null || !lobbyHandler.isInLobby(leader)) {
                continue;
            }

            if (!settingHandler.getSetting(leader, Setting.RECEIVE_DUELS)) {
                continue;
            }

            if (MicetPvP.getInstance().getEventManager() != null
                    && MicetPvP.getInstance().getEventManager().isInAnyEvent(party)) {
                continue;
            }

            buttons.put(index++, new OtherPartyButton(party));
        }

        return buttons;
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 9 * 6;
    }

    @Override
    public int getMaxItemsPerPage(Player player) {
        return 9 * 5;
    }
}
