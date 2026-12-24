package eu.bcz.micetpvp.event.menu;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lists all active public Events & Tournaments for joining or spectating.
 */
public final class ActiveEventsMenu extends Menu {

    public ActiveEventsMenu() {
        super();
        setAutoUpdate(true);
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.DARK_PURPLE + MenuText.text(player, "menu.event-active-title");
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        EventManager manager = MicetPvP.getInstance().getEventManager();
        if (manager == null) {
            return buttons;
        }

        for (EventSession session : manager.getActivePublicSessions()) {
            buttons.put(buttons.size(), new ActiveSessionButton(session));
        }

        if (buttons.isEmpty()) {
            player.closeInventory();
        }
        return buttons;
    }

    private static final class ActiveSessionButton extends Button {
        private final EventSession session;

        private ActiveSessionButton(EventSession session) {
            this.session = session;
        }

        @Override
        public String getName(Player player) {
            return ChatColor.AQUA.toString() + ChatColor.BOLD
                    + EventMenuText.name(player, session.getType())
                    + MenuText.text(player, "ui.event-2")
                    + ChatColor.GRAY + " (#" + session.getId() + ")";
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lines = new ArrayList<>();
            lines.add("");
            lines.add(MenuText.text(player, "menu.event-active-id", session.getId()));
            lines.add(MenuText.text(player, "ui.hosted-by") + session.getHostName());

            if (session.getType() == EventType.TOURNAMENT && session.getMode() instanceof TournamentMode) {
                TournamentMode tm = (TournamentMode) session.getMode();
                KitType kit = session.getOptions().resolveKitType();
                lines.add(MenuText.text(player, "menu.event-active-kit",
                        kit != null ? kit.getDisplayName() : String.valueOf(session.getOptions().getKitId())));
                lines.add(MenuText.text(player, "ui.players") + tm.getActiveTeamCount()
                        + "/" + session.getOptions().getRequiredTeams());
                if (tm.getCurrentRound() > 0) {
                    lines.add(MenuText.text(player, "menu.event-active-round", tm.getCurrentRound()));
                }
            } else {
                int max = session.getMaxPlayers();
                lines.add(MenuText.text(player, "ui.players") + session.getParticipants().size()
                        + (max <= 0 ? "" : "/" + max));
            }

            String stateKey = "menu.state-" + session.getState().name().toLowerCase(Locale.ROOT);
            lines.add(MenuText.text(player, "ui.state") + MenuText.text(player, stateKey));
            lines.add(" ");

            boolean joinable = isJoinable(session);
            lines.add(MenuText.text(player, joinable
                    ? "ui.left-click-to-join-the-event"
                    : "ui.left-click-to-spectate-the-event"));
            return lines;
        }

        @Override
        public Material getMaterial(Player player) {
            return session.getType().getIconMaterial();
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            player.closeInventory();
            EventManager manager = MicetPvP.getInstance().getEventManager();
            if (manager == null) {
                return;
            }
            if (isJoinable(session)) {
                manager.joinPublic(player, session);
            } else if (session.getType() == EventType.TOURNAMENT) {
                new TournamentLiveMatchesMenu(session).openMenu(player);
            } else {
                manager.spectatePublic(player, session);
            }
        }

        private static boolean isJoinable(EventSession session) {
            if (session.getState() == EventState.RECRUITING) {
                return true;
            }
            return session.getType() == EventType.TOURNAMENT
                    && session.getMode() instanceof TournamentMode
                    && ((TournamentMode) session.getMode()).isInInitialCountdown();
        }
    }
}
