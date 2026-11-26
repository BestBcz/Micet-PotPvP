package eu.bcz.micetpvp.morpheus.menu;

import eu.bcz.micetpvp.locale.EventMenuText;

import eu.bcz.micetpvp.locale.MenuText;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import com.qrakn.morpheus.game.GameState;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.apache.commons.lang.StringUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.*;

public class EventsMenu extends Menu {

    public EventsMenu() {
        super();
        setAutoUpdate(true);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> toReturn = new HashMap<>();

        for (Game game : GameQueue.INSTANCE.getCurrentGames()) {
            toReturn.put(toReturn.size(), new Button() {
                @Override
                public String getName(Player player) {
                    return ChatColor.AQUA.toString() + ChatColor.BOLD + EventMenuText.name(player, game.getEvent()) + MenuText.text(player, "ui.event-2");
                }

                @Override
                public List<String> getDescription(Player player) {

                    List<String> lines = new ArrayList<>();

                    for (String line : Arrays.asList(
                            "",
                            MenuText.text(player, "ui.hosted-by") + game.getHost().getDisplayName(),
                            MenuText.text(player, "ui.players") + game.getPlayers().size() + (game.getMaxPlayers() == -1 ? "" : "/" + game.getMaxPlayers()),
                            MenuText.text(player, "ui.state") + MenuText.text(player, "menu.state-" + game.getState().name().toLowerCase(java.util.Locale.ROOT)) + "..",
                            " ",
                            (game.getState() == GameState.STARTING ? MenuText.text(player, "ui.left-click-to-join-the-event") : MenuText.text(player, "ui.left-click-to-spectate-the-event")))) {
                        lines.add(ChatColor.translateAlternateColorCodes('&', line));
                    }

                    return lines;
                }

                @Override
                public Material getMaterial(Player player) {
                    return game.getEvent().getIcon().getType();
                }

                @Override
                public byte getDamageValue(Player player) {
                    return (byte) game.getEvent().getIcon().getDurability();
                }

                @Override
                public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
                    player.closeInventory();
                    if (game.getState() == GameState.STARTING) {
                        if (game.getMaxPlayers() > 0 && game.getPlayers().size() >= game.getMaxPlayers()) {
                            player.sendMessage(ChatColor.RED + "This event is currently full! Sorry!");
                            return;
                        }
                        game.add(player);
                    } else {
                        game.addSpectator(player, true);
                    }
                }
            });
        }

        if (toReturn.isEmpty()) {
            player.closeInventory();
        }
        return toReturn;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.DARK_PURPLE + MenuText.text(player, "ui.join-an-event");
    }

}
