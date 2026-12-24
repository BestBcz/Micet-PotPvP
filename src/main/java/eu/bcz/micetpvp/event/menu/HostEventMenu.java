package eu.bcz.micetpvp.event.menu;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified host menu used for BOTH Public events (from MicetMenu / /event host)
 * and Party-private events (from Party Hotbar Slot 1 / /event party).
 */
public final class HostEventMenu extends Menu {

    private final EventScope scope;

    public HostEventMenu(EventScope scope) {
        super();
        this.scope = scope;
        setPlaceholder(true);
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 27;
    }

    @Override
    public String getTitle(Player player) {
        String key = scope == EventScope.PARTY ? "menu.event-host-party-title" : "menu.event-host-public-title";
        return ChatColor.DARK_PURPLE + MenuText.text(player, key);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        int[] slots = { 10, 11, 13, 15, 16 };
        EventType[] types = EventType.values();
        for (int i = 0; i < types.length && i < slots.length; i++) {
            buttons.put(slots[i], new HostModeButton(types[i]));
        }
        return buttons;
    }

    private final class HostModeButton extends Button {
        private final EventType type;

        private HostModeButton(EventType type) {
            this.type = type;
        }

        @Override
        public String getName(Player player) {
            boolean permitted = scope == EventScope.PARTY || type.canHostPublic(player);
            return (permitted ? ChatColor.GREEN : ChatColor.RED) + EventMenuText.name(player, type);
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + EventMenuText.description(player, type));
            lore.add("");
            if (scope == EventScope.PUBLIC) {
                if (!type.canHostPublic(player)) {
                    lore.add(MenuText.text(player, "menu.event-host-permission-required"));
                } else {
                    EventManager manager = MicetPvP.getInstance().getEventManager();
                    long remaining = manager == null ? 0L : manager.getRemainingCooldownMillis(player);
                    if (remaining > 0L) {
                        lore.add(MenuText.text(player, "menu.event-host-cooldown",
                                EventManager.formatCooldown(remaining)));
                    } else {
                        lore.add(MenuText.text(player, "menu.event-host-click"));
                    }
                }
            } else {
                lore.add(MenuText.text(player, "menu.event-host-click"));
            }
            return lore;
        }

        @Override
        public Material getMaterial(Player player) {
            return type.getIconMaterial();
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (scope == EventScope.PUBLIC && !type.canHostPublic(player)) {
                player.closeInventory();
                MenuText.send(player, "event.host-no-permission");
                return;
            }
            if (type == EventType.TOURNAMENT) {
                new HostTournamentMenu(scope).openMenu(player);
            } else {
                new EventOptionsMenu(scope, type).openMenu(player);
            }
        }
    }
}
