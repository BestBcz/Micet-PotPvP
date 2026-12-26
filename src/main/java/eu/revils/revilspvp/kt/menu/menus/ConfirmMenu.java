package eu.revils.revilspvp.kt.menu.menus;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.revils.revilspvp.kt.menu.buttons.BooleanButton;
import eu.revils.revilspvp.kt.util.Callback;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class ConfirmMenu extends Menu {
    private final Callback<Boolean> callback;

    public ConfirmMenu(String title, Callback<Boolean> callback) {
        super(title);
        this.callback = callback;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        for (int i = 0; i < 9; i++) {
            buttons.put(i, i == 3 || i == 5 ? new BooleanButton(i == 3, callback)
                    : Button.placeholder(Material.STAINED_GLASS_PANE, (byte) 14));
        }
        return buttons;
    }
}
