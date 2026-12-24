package eu.bcz.micetpvp.arena.menu.manageschematic;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaSchematic;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ManageEventsMenu extends Menu {

    private final ArenaSchematic schematic;

    public ManageEventsMenu(ArenaSchematic schematic) {
        super();
        setAutoUpdate(true);

        this.schematic = schematic;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        for (EventType event : EventType.getArenaBoundTypes()) {
            buttons.put(buttons.size(), new Button() {
                @Override
                public String getName(Player player) {
                    if (schematic.getEventType() == event) {
                        return ChatColor.GREEN + EventMenuText.name(player, event);
                    } else {
                        return ChatColor.RED + EventMenuText.name(player, event);
                    }
                }

                @Override
                public List<String> getDescription(Player player) {
                    List<String> toReturn = new ArrayList<>();

                    if (schematic.getEventType() != event) {
                        toReturn.add(ChatColor.GRAY + MenuText.text(player, "ui.click-to-lock-this-arena-to-the")
                                + EventMenuText.name(player, event) + MenuText.text(player, "ui.event"));
                    } else {
                        toReturn.add(ChatColor.GRAY + MenuText.text(player, "ui.click-to-unbind-this-arena-from-the")
                                + EventMenuText.name(player, event) + MenuText.text(player, "ui.event"));
                    }

                    return toReturn;
                }

                @Override
                public Material getMaterial(Player player) {
                    return event.getIconMaterial();
                }

                @Override
                public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
                    if (schematic.getEventType() != event) {
                        clearModeFlags(schematic);
                        schematic.setEventName(event.getId());
                    } else {
                        schematic.setEventName(null);
                    }
                    persistSchematics();
                }
            });
        }

        buttons.put(buttons.size(), new Button() {
            @Override
            public String getName(Player player) {
                return ChatColor.RED + MenuText.text(player, "ui.unbind-event");
            }

            @Override
            public List<String> getDescription(Player player) {
                List<String> description = new ArrayList<>();
                description.add(ChatColor.GRAY + (schematic.isEventBound()
                        ? MenuText.text(player, "ui.currently-bound") + EventMenuText.name(player, schematic.getEventName())
                        : MenuText.text(player, "ui.no-event-is-currently-bound")));
                description.add(ChatColor.GRAY + MenuText.text(player, "ui.unbound-arenas-can-be-used-for-eligible-normal-matches"));
                return description;
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.INK_SACK;
            }

            @Override
            public byte getDamageValue(Player player) {
                return 1;
            }

            @Override
            public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
                schematic.setEventName(null);
                persistSchematics();
            }
        });

        return buttons;
    }

    private static void clearModeFlags(ArenaSchematic schematic) {
        schematic.setCaveUHCOnly(false);
        schematic.setBuildUHCOnly(false);
        schematic.setHCFOnly(false);
        schematic.setSpleefOnly(false);
        schematic.setSumoOnly(false);
        schematic.setTeamFightsOnly(false);
        schematic.setBedFightOnly(false);
        schematic.setTopFightOnly(false);
        schematic.setBoxingOnly(false);
        schematic.setFireballFightOnly(false);
        schematic.setBlockFightOnly(false);
        schematic.setEmeraldRushOnly(false);
        schematic.setSkyWarsOnly(false);
        schematic.setFinalUhcOnly(false);
        schematic.setSupportsRanked(false);
    }

    private static void persistSchematics() {
        MicetPvP plugin = MicetPvP.getInstance();
        if (plugin != null && plugin.getArenaHandler() != null) {
            try {
                plugin.getArenaHandler().saveSchematics();
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
    }

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "menu.arena-events-title", schematic.getName());
    }

}
