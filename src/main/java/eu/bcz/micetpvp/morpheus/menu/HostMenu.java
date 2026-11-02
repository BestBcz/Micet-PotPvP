package eu.bcz.micetpvp.morpheus.menu;

import eu.bcz.micetpvp.locale.MenuText;

import com.qrakn.morpheus.game.event.GameEvent;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

public class HostMenu extends Menu {

    public HostMenu() {
        super();
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> toReturn = new HashMap<>();

        for (GameEvent event : GameEvent.getEvents()) {
            toReturn.put(toReturn.size(), new HostEventButton(event));
        }

        return toReturn;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.DARK_PURPLE + MenuText.text(player, "ui.host-an-event");
    }

}
