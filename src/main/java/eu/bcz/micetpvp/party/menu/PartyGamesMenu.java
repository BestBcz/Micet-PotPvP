package eu.bcz.micetpvp.party.menu;

import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.party.command.PartyBotFightCommand;
import eu.bcz.micetpvp.party.command.PartyFfaCommand;
import eu.bcz.micetpvp.party.command.PartyTeamSplitCommand;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Secondary selector menu opened from Party Leader hotbar slot 0 (Split Match / FFA / Party Vs Bot).
 */
public final class PartyGamesMenu extends Menu {

    public PartyGamesMenu() {
        super();
        setPlaceholder(true);
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 27;
    }

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "ui.party-games-title");
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(11, new ActionButton(
                Material.DIAMOND_AXE,
                "ui.party-games-split-name",
                "ui.party-games-split-lore",
                PartyTeamSplitCommand::partyTeamSplit));

        buttons.put(13, new ActionButton(
                Material.GOLD_AXE,
                "ui.party-games-ffa-name",
                "ui.party-games-ffa-lore",
                PartyFfaCommand::partyFfa));

        buttons.put(15, new ActionButton(
                Material.IRON_AXE,
                "ui.party-games-bot-name",
                "ui.party-games-bot-lore",
                PartyBotFightCommand::partyBotFight));

        return buttons;
    }

    private static final class ActionButton extends Button {
        private final Material material;
        private final String nameKey;
        private final String loreKey;
        private final java.util.function.Consumer<Player> action;

        private ActionButton(Material material, String nameKey, String loreKey,
                             java.util.function.Consumer<Player> action) {
            this.material = material;
            this.nameKey = nameKey;
            this.loreKey = loreKey;
            this.action = action;
        }

        @Override
        public String getName(Player player) {
            return MenuText.text(player, nameKey);
        }

        @Override
        public List<String> getDescription(Player player) {
            return Collections.singletonList(MenuText.text(player, loreKey));
        }

        @Override
        public Material getMaterial(Player player) {
            return material;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            player.closeInventory();
            action.accept(player);
        }
    }
}
