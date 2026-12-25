package eu.bcz.micetpvp.event.menu;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventConfig;
import eu.bcz.micetpvp.event.EventConfig.SkywarsTypeConfig;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventOptions;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.util.menu.MenuBackButton;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parameter configuration menu for Sumo, Brackets, LMS, and Skywars.
 * Dynamically resolves kits and Skywars loot types from standalone events.yml.
 */
public final class EventOptionsMenu extends Menu {

    private final EventScope scope;
    private final EventType type;

    private int teamSizeIndex = 0; // 0 -> 1v1, 1 -> 2v2
    private final List<KitType> validKits;
    private int kitIndex = 0;
    private final List<SkywarsTypeConfig> skywarsTypes;
    private int skywarsTypeIndex = 0;

    public EventOptionsMenu(EventScope scope, EventType type) {
        super();
        this.scope = scope;
        this.type = type;
        setUpdateAfterClick(true);
        setPlaceholder(true);

        EventManager manager = MicetPvP.getInstance().getEventManager();
        EventConfig config = manager != null ? manager.getConfig() : EventConfig.loadBundledDefault();
        this.validKits = (type == EventType.BRACKETS || type == EventType.LMS)
                ? config.resolveValidKits(type)
                : Collections.emptyList();
        this.skywarsTypes = type == EventType.SKYWARS
                ? new ArrayList<>(config.getSkywarsTypes().values())
                : Collections.emptyList();
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 27;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.AQUA + MenuText.text(player, "menu.event-options-title",
                EventMenuText.name(player, type));
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(0, new MenuBackButton(p -> new HostEventMenu(scope).openMenu(p)));
        buttons.put(11, new TeamSizeButton());

        if (type == EventType.BRACKETS || type == EventType.LMS) {
            buttons.put(13, new KitOptionButton());
        } else if (type == EventType.SKYWARS) {
            buttons.put(13, new SkywarsTypeButton());
        }

        buttons.put(15, new StartButton());
        return buttons;
    }

    private final class TeamSizeButton extends Button {
        @Override
        public String getName(Player player) {
            return ChatColor.AQUA + MenuText.text(player, "menu.team-size");
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lines = new ArrayList<>();
            lines.add((teamSizeIndex == 0 ? ChatColor.AQUA + "» " + ChatColor.WHITE : ChatColor.GRAY.toString()) + "1v1");
            lines.add((teamSizeIndex == 1 ? ChatColor.AQUA + "» " + ChatColor.WHITE : ChatColor.GRAY.toString()) + "2v2");
            lines.add("");
            lines.add(MenuText.text(player, "menu.event-tournament-click-cycle"));
            return lines;
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.DIAMOND_HELMET;
        }

        @Override
        public int getAmount(Player player) {
            return teamSizeIndex == 1 ? 2 : 1;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            teamSizeIndex = (teamSizeIndex + 1) % 2;
        }
    }

    private final class KitOptionButton extends Button {
        @Override
        public String getName(Player player) {
            return ChatColor.AQUA + MenuText.text(player, "menu.event-kit");
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lines = new ArrayList<>();
            if (validKits.isEmpty()) {
                lines.add(MenuText.text(player, "event.no-kits-configured"));
                return lines;
            }
            for (int i = 0; i < validKits.size(); i++) {
                String prefix = i == kitIndex ? ChatColor.AQUA + "» " + ChatColor.WHITE : ChatColor.GRAY.toString();
                lines.add(prefix + validKits.get(i).getMenuDisplayName());
            }
            lines.add("");
            lines.add(MenuText.text(player, "menu.event-tournament-click-cycle"));
            return lines;
        }

        @Override
        public Material getMaterial(Player player) {
            if (validKits.isEmpty()) {
                return Material.REDSTONE_BLOCK;
            }
            return validKits.get(kitIndex).getIcon().getItemType();
        }

        @Override
        public byte getDamageValue(Player player) {
            if (validKits.isEmpty()) {
                return 0;
            }
            return validKits.get(kitIndex).getIcon().getData();
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (!validKits.isEmpty()) {
                kitIndex = (kitIndex + 1) % validKits.size();
            }
        }
    }

    private final class SkywarsTypeButton extends Button {
        @Override
        public String getName(Player player) {
            return ChatColor.AQUA + MenuText.text(player, "menu.event-type");
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < skywarsTypes.size(); i++) {
                String prefix = i == skywarsTypeIndex ? ChatColor.AQUA + "» " + ChatColor.WHITE : ChatColor.GRAY.toString();
                lines.add(prefix
                        + EventMenuText.skywarsTypeName(player, skywarsTypes.get(i).getName()));
            }
            lines.add("");
            lines.add(MenuText.text(player, "menu.event-tournament-click-cycle"));
            return lines;
        }

        @Override
        public Material getMaterial(Player player) {
            if (skywarsTypes.isEmpty()) {
                return Material.STONE_SWORD;
            }
            return skywarsTypes.get(skywarsTypeIndex).getIcon().getType();
        }

        @Override
        public byte getDamageValue(Player player) {
            if (skywarsTypes.isEmpty()) {
                return 0;
            }
            ItemStack icon = skywarsTypes.get(skywarsTypeIndex).getIcon();
            return (byte) icon.getDurability();
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            if (!skywarsTypes.isEmpty()) {
                skywarsTypeIndex = (skywarsTypeIndex + 1) % skywarsTypes.size();
            }
        }
    }

    private final class StartButton extends Button {
        @Override
        public String getName(Player player) {
            return ChatColor.AQUA + ChatColor.BOLD.toString() + MenuText.text(player, "ui.start")
                    + EventMenuText.name(player, type) + MenuText.text(player, "ui.event-2");
        }

        @Override
        public List<String> getDescription(Player player) {
            return Collections.singletonList(ChatColor.GRAY + MenuText.text(player, "ui.click-to-start-the-event"));
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.EMERALD;
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            player.closeInventory();
            if ((type == EventType.BRACKETS || type == EventType.LMS) && validKits.isEmpty()) {
                MenuText.send(player, "event.no-kits-configured");
                return;
            }

            EventOptions.Builder builder = EventOptions.builder()
                    .teamSize(teamSizeIndex == 1 ? 2 : 1);
            if (!validKits.isEmpty()) {
                builder.kit(validKits.get(kitIndex));
            }
            if (!skywarsTypes.isEmpty()) {
                builder.skywarsType(skywarsTypes.get(skywarsTypeIndex).getName());
            }

            EventManager manager = MicetPvP.getInstance().getEventManager();
            if (scope == EventScope.PARTY) {
                manager.hostParty(player, type, builder.build());
            } else {
                manager.hostPublic(player, type, builder.build());
            }
        }
    }
}
