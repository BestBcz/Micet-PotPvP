package eu.bcz.micetpvp.kittype.menu.manage;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.command.ManageCommand;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.util.menu.MenuBackButton;
import eu.bcz.micetpvp.util.menu.BooleanTraitButton;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Mazen Kotb
 */
public class ManageKitTypeMenu extends Menu {

    private final KitType type;

    public ManageKitTypeMenu(KitType type) {
        super();

        setNoncancellingInventory(true);
        setUpdateAfterClick(false);

        this.type = type;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        // Vertical row
        for (int i = 1; i <= 5; i++) {
            buttons.put(getSlot(1, i), Button.placeholder(Material.OBSIDIAN));
        }

        // Horizontal row
        for (int i = 1; i <= 8; i++) {
            buttons.put(getSlot(i, 1), Button.placeholder(Material.OBSIDIAN));
        }

        buttons.put(getSlot(0, 0), new BooleanTraitButton<>(type, MenuText.text(player, "ui.beta"), KitType::setBeta, KitType::isBeta, KitType::saveAsync));
        buttons.put(getSlot(0, 1), new BooleanTraitButton<>(type, MenuText.text(player, "ui.hidden"), KitType::setHidden, KitType::isHidden, KitType::saveAsync));
        buttons.put(getSlot(0, 2), new BooleanTraitButton<>(type, MenuText.text(player, "ui.editor-item-spawn"), KitType::setEditorSpawnAllowed, KitType::isEditorSpawnAllowed, KitType::saveAsync));
        buttons.put(getSlot(0, 3), new BooleanTraitButton<>(type, MenuText.text(player, "ui.health-shown"), KitType::setHealthShown, KitType::isHealthShown, KitType::saveAsync));
        buttons.put(getSlot(0, 4), new BooleanTraitButton<>(type, MenuText.text(player, "ui.building-allowed"), KitType::setBuildingAllowed, KitType::isBuildingAllowed, KitType::saveAsync));
        buttons.put(getSlot(0, 5), new BooleanTraitButton<>(type, MenuText.text(player, "ui.hardcore-healing"), KitType::setHardcoreHealing, KitType::isHardcoreHealing, KitType::saveAsync));
        buttons.put(getSlot(0, 6), new BooleanTraitButton<>(type, MenuText.text(player, "ui.pearl-damage"), KitType::setPearlDamage, KitType::isPearlDamage, KitType::saveAsync));
        buttons.put(getSlot(0, 7), new BooleanTraitButton<>(type, MenuText.text(player, "ui.supports-ranked"), KitType::setSupportsRanked, KitType::isSupportsRanked, KitType::saveAsync));
        buttons.put(getSlot(0, 8), new BooleanTraitButton<>(type, MenuText.text(player, "ui.no-hunger"), KitType::setNoHunger, KitType::isNoHunger, KitType::saveAsync));
        buttons.put(getSlot(1, 8), new Button() {

            @Override
            public String getName(Player player) {
                return ChatColor.RED.toString() + ChatColor.BOLD + MenuText.text(player, "ui.wipe-existing-kits");
            }

            @Override
            public List<String> getDescription(Player player) {
                return ImmutableList.of(
                    "",
                    ChatColor.RED + MenuText.text(player, "ui.removes-all-saved") + type.getMenuDisplayName() + ChatColor.RED + MenuText.text(player, "ui.kits"),
                    ChatColor.RED + MenuText.text(player, "ui.includes-online-and-offline-players"),
                    "",
                    ChatColor.RED + MenuText.text(player, "ui.for-safety-reasons-this-button-is-disabled"),
                    ChatColor.RED + MenuText.text(player, "ui.use-kit-wipekits-type") + type.getId().toLowerCase()
                );
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.TNT;
            }

        });

        buttons.put(getSlot(1, 0), new SaveKitTypeButton(type));
        buttons.put(getSlot(2, 0), new CancelKitTypeEditButton());

        buttons.put(getSlot(8, 0), new MenuBackButton(p -> new ManageCommand.ManageMenu().openMenu(p)));

        ItemStack[] kit = type.getEditorItems();
        int x = 0;
        int y = 0;

        for (ItemStack editorItem : kit) {
            if (editorItem != null) {
                if (editorItem.getType() != Material.AIR) {
                    buttons.put(getSlot(x + 2, y + 2), nonCancellingItem(editorItem));
                }
            }

            x++;

            if (x > 6) {
                x = 0;
                y++;

                if (y >= 4) {
                    break;
                }
            }
        }

        return buttons;
    }

    private Button nonCancellingItem(ItemStack stack) {
        return new Button() {
            @Override
            public ItemStack getButtonItem(Player player) {
                return stack;
            }

            @Override
            public String getName(Player player) {
                return stack.getItemMeta().getDisplayName();
            }

            @Override
            public List<String> getDescription(Player player) {
                return stack.getItemMeta().getLore();
            }

            @Override
            public Material getMaterial(Player player) {
                return stack.getType();
            }

            @Override
            public boolean shouldCancel(Player player, int slot, ClickType clickType) {
                return false;
            }
        };
    }
    @Override
    public String getTitle(Player player) {
        return type.formatMenuTitle(MenuText.text(player, "ui.editing"), "");
    }

}
