package eu.bcz.micetpvp.event.menu;

import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.mode.TournamentSpectatorController;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.match.Match;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.pagination.PaginatedMenu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Live match switcher menu for Tournament spectators (bye teams, eliminated players, and lobby NPC viewers).
 */
public final class TournamentLiveMatchesMenu extends PaginatedMenu {

    private final EventSession tournamentSession;

    public TournamentLiveMatchesMenu(EventSession tournamentSession) {
        this.tournamentSession = tournamentSession;
        setAutoUpdate(true);
    }

    @Override
    public String getPrePaginatedTitle(Player player) {
        return ChatColor.DARK_PURPLE + MenuText.text(player, "menu.event-tournament-live-title");
    }

    @Override
    public Map<Integer, Button> getAllPagesButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        if (tournamentSession == null || !(tournamentSession.getMode() instanceof TournamentMode)) {
            return buttons;
        }
        TournamentMode mode = (TournamentMode) tournamentSession.getMode();
        List<Match> live = mode.getLiveMatches();
        int idx = 0;
        for (Match match : live) {
            if (match.getTeams().size() < 2) {
                continue;
            }
            buttons.put(idx++, new TournamentMatchButton(match));
        }
        return buttons;
    }

    private static final class TournamentMatchButton extends Button {
        private final Match match;

        private TournamentMatchButton(Match match) {
            this.match = match;
        }

        @Override
        public String getName(Player player) {
            String left = TournamentSpectatorController.describeTeam(match.getTeams().get(0));
            String right = TournamentSpectatorController.describeTeam(match.getTeams().get(1));
            return ChatColor.AQUA + left + ChatColor.YELLOW + " vs " + ChatColor.AQUA + right;
        }

        @Override
        public List<String> getDescription(Player player) {
            KitType kit = match.getKitType();
            return Arrays.asList(
                    MenuText.text(player, "menu.event-active-kit", kit != null ? kit.getDisplayName() : ""),
                    "",
                    MenuText.text(player, "menu.event-tournament-spectate-click")
            );
        }

        @Override
        public Material getMaterial(Player player) {
            KitType kit = match.getKitType();
            return kit != null && kit.getIcon() != null ? kit.getIcon().getItemType() : Material.DIAMOND_SWORD;
        }

        @Override
        public byte getDamageValue(Player player) {
            KitType kit = match.getKitType();
            return kit != null && kit.getIcon() != null ? kit.getIcon().getData() : 0;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            player.closeInventory();
            TournamentSpectatorController.switchSpectatorMatch(player, match);
        }
    }
}
