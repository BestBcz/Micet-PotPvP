package eu.bcz.micetpvp.setting.menu;

import eu.bcz.micetpvp.locale.MenuText;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.bcz.micetpvp.setting.Setting;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Menu used by /settings to let players toggle settings
 */
public final class SettingsMenu extends Menu {

    public SettingsMenu() {
        super();

        setReadOnly(true);
        setAutoUpdate(true);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        int index = 0;

        for (Setting setting : Setting.values()) {
            if (setting == Setting.VIEW_OTHERS_LIGHTNING || setting == Setting.MENU_LANGUAGE_ENGLISH) {
                continue;
            }

            if (setting.canUpdate(player)) {
                buttons.put(index++, new SettingButton(setting));
            }
        }

        return buttons;
    }

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "ui.edit-settings");
    }

}
