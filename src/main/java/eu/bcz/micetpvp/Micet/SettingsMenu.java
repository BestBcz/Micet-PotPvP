package eu.bcz.micetpvp.Micet;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.preference.PreferenceButton;
import eu.bcz.micetpvp.preference.PreferencesMenu;
import eu.bcz.micetpvp.setting.Setting;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SettingsMenu extends Menu {
    public SettingsMenu() {
        super("settings.title");
        setReadOnly(true);
        setAutoUpdate(true);
    }

    @Override public int size(Map<Integer, ? extends Button> buttons) { return 27; }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(10, new PreferenceButton(MenuText.text(player, "settings.preferences"), Material.LEASH,
                p -> new PreferencesMenu().openMenu(p), MenuText.text(player, "settings.preferences-description")));
        buttons.put(12, new PreferenceButton(MenuText.text(player, "settings.edit-kit"), Material.BOOK,
                p -> { p.closeInventory(); p.performCommand("editkits"); }, MenuText.text(player, "settings.edit-kit-description")));
        buttons.put(14, new PreferenceButton(MenuText.text(player, "settings.options"), Material.REDSTONE,
                p -> { p.closeInventory(); p.performCommand("options"); }, MenuText.text(player, "settings.options-description")));
        buttons.put(16, new Button() {
            @Override public String getName(Player viewer) { return MenuText.text(viewer, "settings.language.name"); }
            @Override public Material getMaterial(Player viewer) {
                return MenuText.isEnglish(viewer) ? Material.LEVER : Material.REDSTONE_TORCH_ON;
            }
            @Override public List<String> getDescription(Player viewer) {
                return MenuText.lines(viewer, MenuText.isEnglish(viewer)
                        ? "settings.language.current-english" : "settings.language.current-chinese",
                        MenuText.isEnglish(viewer)
                        ? "settings.language.switch-chinese" : "settings.language.switch-english");
            }
            @Override public void clicked(Player viewer, int slot, ClickType click, InventoryView view) {
                MicetPvP plugin = MicetPvP.getInstance();
                plugin.getSettingHandler().updateSetting(viewer, Setting.MENU_LANGUAGE_ENGLISH,
                        !MenuText.isEnglish(viewer));
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (viewer.isOnline() && Menu.getCurrentlyOpenedMenus().get(viewer.getName()) == SettingsMenu.this) {
                        new SettingsMenu().openMenu(viewer);
                    }
                });
            }
        });
        return buttons;
    }
}
