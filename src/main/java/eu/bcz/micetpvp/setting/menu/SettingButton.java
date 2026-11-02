package eu.bcz.micetpvp.setting.menu;

import com.google.common.base.Preconditions;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.List;

/**
 * Button used by {@link SettingsMenu} to render a {@link Setting}
 */
final class SettingButton extends Button {

    private static final String ENABLED_ARROW = ChatColor.GOLD.toString() + ChatColor.BOLD + "  ► ";
    private static final String DISABLED_SPACER = "    ";

    private final Setting setting;

    SettingButton(Setting setting) {
        this.setting = Preconditions.checkNotNull(setting, "setting");
    }

    @Override
    public String getName(Player player) {
        return MenuText.resolve(player, setting.getName());
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();

        description.add("");
        for (String line : setting.getDescription()) description.add(MenuText.resolve(player, line));
        description.add("");

        if (MicetPvP.getInstance().getSettingHandler().getSetting(player, setting)) {
            description.add(ENABLED_ARROW + MenuText.resolve(player, setting.getEnabledText()));
            description.add(DISABLED_SPACER + MenuText.resolve(player, setting.getDisabledText()));
        } else {
            description.add(DISABLED_SPACER + MenuText.resolve(player, setting.getEnabledText()));
            description.add(ENABLED_ARROW + MenuText.resolve(player, setting.getDisabledText()));
        }

        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return setting.getIcon();
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        if (!setting.canUpdate(player)) {
            return;
        }

        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();

        boolean enabled = !settingHandler.getSetting(player, setting);
        settingHandler.updateSetting(player, setting, enabled);
    }

}
