package eu.bcz.micetpvp.Micet;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SettingsMenu extends Menu {

    public SettingsMenu() {
        super(ChatColor.translateAlternateColorCodes('&', "&b竞技场 设置"));
        setReadOnly(true);
        setAutoUpdate(true);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(11, new eu.bcz.micetpvp.preference.PreferenceButton("偏好设置", Material.LEASH,
                p -> new eu.bcz.micetpvp.preference.PreferencesMenu().openMenu(p), "地图与 Bot 延迟偏好"));

        buttons.put(13, new SettingItemButton(Material.BOOK,
                "&b编辑Kit",
                Arrays.asList("&7点击编辑您的Kit"),
                "editkits"));

        buttons.put(15, new SettingItemButton(Material.REDSTONE,
                "&b竞技场设置",
                Arrays.asList("&7点击修改您的竞技场偏好"),
                "options"));

        buttons.put(26, new SettingItemButton(Material.STAINED_GLASS_PANE, (byte) 15,
                "&b",
                Arrays.asList(""),
                ""));

        return buttons;
    }

    private static class SettingItemButton extends Button {
        private final Material material;
        private final byte data;
        private final String name;
        private final List<String> lore;
        private final String command;

        public SettingItemButton(Material material, String name, List<String> lore, String command) {
            this(material, (byte) 0, name, lore, command);
        }

        public SettingItemButton(Material material, byte data, String name, List<String> lore, String command) {
            this.material = material;
            this.data = data;
            this.name = name;
            this.lore = lore;
            this.command = command;
        }

        @Override
        public String getName(Player player) {
            return ChatColor.translateAlternateColorCodes('&', name);
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> coloredLore = new ArrayList<>();
            if (lore != null) {
                for (String line : lore) {
                    coloredLore.add(ChatColor.translateAlternateColorCodes('&', line));
                }
            }
            return coloredLore;
        }

        @Override
        public Material getMaterial(Player player) {
            return material;
        }

        @Override
        public byte getDamageValue(Player player) {
            return data;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (command != null && !command.isEmpty()) {
                if (command.equalsIgnoreCase("killeffect") && Bukkit.getPluginCommand(command) == null) {
                    player.closeInventory();
                    player.sendMessage(ChatColor.RED + "击杀特效插件未安装或未启用。");
                    return;
                }

                player.closeInventory();
                player.performCommand(command);
            }
        }
    }
}
