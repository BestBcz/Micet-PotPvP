package eu.bcz.micetpvp.event.menu;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.builduhc.BuildUhcMode;
import eu.bcz.micetpvp.builduhc.BuildUhcRules;
import eu.bcz.micetpvp.event.EventConfig;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventOptions;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.bcz.micetpvp.util.menu.MenuBackButton;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Visual configuration menu for hosting either a Public or Party-internal Tournament.
 */
public final class HostTournamentMenu extends Menu {

    private final EventScope scope;
    private final List<Integer> teamSizeOptions;
    private final List<Integer> requiredTeamOptions;

    private KitType selectedKit;
    private KbSelection kbSelection;
    private BuildUhcMode buildUhcMode = BuildUhcMode.NORMAL;
    private int teamSizeIndex = 0;
    private int requiredTeamsIndex = 0;

    public HostTournamentMenu(EventScope scope) {
        super();
        this.scope = scope;
        setUpdateAfterClick(true);
        setPlaceholder(true);

        EventManager manager = MicetPvP.getInstance().getEventManager();
        EventConfig config = manager != null ? manager.getConfig() : EventConfig.loadBundledDefault();
        this.teamSizeOptions = scope == EventScope.PARTY
                ? Arrays.asList(1, 2)
                : config.getTournamentTeamSizeOptions();
        this.requiredTeamOptions = config.getTournamentRequiredTeamOptions();

        for (KitType kit : KitType.getAllTypes()) {
            if (!kit.isHidden()) {
                this.selectedKit = kit;
                break;
            }
        }
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 27;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.AQUA + MenuText.text(player, "menu.event-tournament-title");
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(0, new MenuBackButton(p -> new HostEventMenu(scope).openMenu(p)));
        buttons.put(11, new KitButton());
        buttons.put(12, new TeamSizeButton());
        if (scope == EventScope.PUBLIC) {
            buttons.put(14, new RequiredTeamsButton());
        }
        buttons.put(16, new StartTournamentButton());
        return buttons;
    }

    private final class KitButton extends Button {
        @Override
        public String getName(Player player) {
            return MenuText.text(player, "menu.event-tournament-kit-button");
        }

        @Override
        public List<String> getDescription(Player player) {
            String kitName = selectedKit == null ? MenuText.text(player, "menu.not-available")
                    : selectedKit.getMenuDisplayName();
            if (selectedKit != null && NoMisplaceKb.isKit(selectedKit) && kbSelection != null) {
                kitName += ChatColor.GRAY + " (" + kbSelection.getDisplayName() + ")";
            } else if (selectedKit != null && BuildUhcRules.isKit(selectedKit)) {
                kitName += ChatColor.GRAY + " (" + buildUhcMode.getDisplayName() + ")";
            }
            return Arrays.asList(
                    MenuText.text(player, "menu.event-tournament-current", kitName),
                    "",
                    MenuText.text(player, "menu.event-tournament-click-select-kit")
            );
        }

        @Override
        public Material getMaterial(Player player) {
            return selectedKit != null && selectedKit.getIcon() != null
                    ? selectedKit.getIcon().getItemType()
                    : Material.DIAMOND_SWORD;
        }

        @Override
        public byte getDamageValue(Player player) {
            return selectedKit != null && selectedKit.getIcon() != null
                    ? selectedKit.getIcon().getData()
                    : 0;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            new SelectKitTypeMenu(kit -> {
                selectedKit = kit;
                kbSelection = null;
                buildUhcMode = BuildUhcMode.NORMAL;
                if (NoMisplaceKb.isKit(kit)) {
                    NoMisplaceKb.choose(player, kit, kb -> {
                        kbSelection = kb;
                        openMenu(player);
                    });
                } else if (BuildUhcRules.isKit(kit)) {
                    BuildUhcRules.choose(player, kit, mode -> {
                        buildUhcMode = mode;
                        openMenu(player);
                    });
                } else {
                    openMenu(player);
                }
            }, false, "menu.select-kit").openMenu(player);
        }
    }

    private final class TeamSizeButton extends Button {
        @Override
        public String getName(Player player) {
            return ChatColor.AQUA + MenuText.text(player, "menu.team-size");
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < teamSizeOptions.size(); i++) {
                int size = teamSizeOptions.get(i);
                String prefix = i == teamSizeIndex ? ChatColor.AQUA + "» " + ChatColor.WHITE : ChatColor.GRAY.toString();
                lines.add(prefix + size + "v" + size);
            }
            lines.add("");
            lines.add(MenuText.text(player, "menu.event-tournament-click-cycle"));
            return lines;
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.DIAMOND_HELMET;
        }

        @Override
        public int getAmount(Player player) {
            return Math.max(1, teamSizeOptions.get(teamSizeIndex));
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            teamSizeIndex = (teamSizeIndex + 1) % teamSizeOptions.size();
        }
    }

    private final class RequiredTeamsButton extends Button {
        @Override
        public String getName(Player player) {
            return ChatColor.AQUA + MenuText.text(player, "menu.event-required-teams");
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < requiredTeamOptions.size(); i++) {
                int count = requiredTeamOptions.get(i);
                String prefix = i == requiredTeamsIndex ? ChatColor.AQUA + "» " + ChatColor.WHITE : ChatColor.GRAY.toString();
                lines.add(prefix + count);
            }
            lines.add("");
            lines.add(MenuText.text(player, "menu.event-tournament-click-cycle"));
            return lines;
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.PAPER;
        }

        @Override
        public int getAmount(Player player) {
            return Math.min(64, Math.max(1, requiredTeamOptions.get(requiredTeamsIndex)));
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            requiredTeamsIndex = (requiredTeamsIndex + 1) % requiredTeamOptions.size();
        }
    }

    private final class StartTournamentButton extends Button {
        @Override
        public String getName(Player player) {
            return MenuText.text(player, "menu.event-tournament-start-button");
        }

        @Override
        public List<String> getDescription(Player player) {
            return Collections.singletonList(ChatColor.GRAY + MenuText.text(player, "ui.click-to-start-the-event"));
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.EMERALD;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (selectedKit == null) {
                player.closeInventory();
                MenuText.send(player, "event.kit-not-found", "null");
                return;
            }
            if (NoMisplaceKb.isKit(selectedKit) && kbSelection == null) {
                NoMisplaceKb.choose(player, selectedKit, kb -> {
                    kbSelection = kb;
                    launch(player);
                });
                return;
            }
            player.closeInventory();
            launch(player);
        }

        private void launch(Player player) {
            EventOptions options = EventOptions.builder()
                    .kit(selectedKit)
                    .teamSize(teamSizeOptions.get(teamSizeIndex))
                    .requiredTeams(requiredTeamOptions.get(requiredTeamsIndex))
                    .kbSelection(kbSelection)
                    .buildUhcMode(buildUhcMode)
                    .build();

            EventManager manager = MicetPvP.getInstance().getEventManager();
            if (scope == EventScope.PARTY) {
                manager.hostParty(player, EventType.TOURNAMENT, options);
            } else {
                manager.hostPublic(player, EventType.TOURNAMENT, options);
            }
        }
    }
}
