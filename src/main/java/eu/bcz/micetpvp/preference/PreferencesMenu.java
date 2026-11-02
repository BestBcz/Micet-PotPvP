package eu.bcz.micetpvp.preference;

import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.arena.menu.select.SelectArenaMenu;
import eu.bcz.micetpvp.Micet.botduel.SelectBotLatencyMenu;
import eu.revils.revilspvp.kt.menu.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import java.util.*;
public final class PreferencesMenu extends Menu {
    public PreferencesMenu() { super(); setReadOnly(true); setPlaceholder(true); }
    @Override public int size(Map<Integer, ? extends Button> buttons) { return 27; }
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(11, new PreferenceButton(MenuText.text(player, "ui.bot-latency-preferences"), Material.REDSTONE, p -> latency(p)));
        buttons.put(15, new PreferenceButton(MenuText.text(player, "ui.map-preferences"), Material.MAP, p -> modes(p)));
        return buttons;
    }
    public static void modes(Player player) {
        if (!MicetPvP.getInstance().getPreferenceHandler().ready(player)) return;
        SelectKitTypeMenu menu = new SelectKitTypeMenu(kit -> new SelectArenaMenu(kit, () -> -1, () -> player.isOnline(),
                range -> modes(player), () -> modes(player), "menu.map-preferences").openMenu(player), "menu.select-mode");
        menu.openMenu(player);
    }
    public static void latency(Player player) {
        if (!MicetPvP.getInstance().getPreferenceHandler().ready(player)) return;
        new SelectBotLatencyMenu(null, null, value -> {
            MicetPvP.getInstance().getPreferenceHandler().update(player, p -> p.withLatency(value, p.isShowLatency()));
            latency(player);
        }, () -> new PreferencesMenu().openMenu(player)).openMenu(player);
    }
    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "ui.preferences");
    }

}
