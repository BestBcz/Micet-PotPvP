package eu.bcz.micetpvp.builduhc;

import eu.bcz.micetpvp.locale.MenuText;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class SelectBuildUhcModeMenu extends Menu {
    private final Callback<BuildUhcMode> callback;
    private final Function<BuildUhcMode, BuildUhcQueuePopulation> population;

    public SelectBuildUhcModeMenu(Callback<BuildUhcMode> callback,
            Function<BuildUhcMode, BuildUhcQueuePopulation> population) {
        super();
        this.callback = callback;
        this.population = population;
        setReadOnly(true);
        setPlaceholder(true);
    }

    @Override public int size(Map<Integer, ? extends Button> buttons) { return 9; }

    @Override public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(3, button(BuildUhcMode.NORMAL));
        buttons.put(5, button(BuildUhcMode.BOWBOOST));
        return buttons;
    }

    private Button button(BuildUhcMode mode) {
        BuildUhcQueuePopulation counts = population == null ? null : population.apply(mode);
        return new Button() {
            @Override public String getName(Player p) {
                return ChatColor.AQUA + (mode == BuildUhcMode.NORMAL ? MenuText.text(p, "ui.normal") : MenuText.text(p, "ui.bowboost"));
            }
            @Override public Material getMaterial(Player p) {
                return mode == BuildUhcMode.NORMAL ? Material.LAVA_BUCKET : Material.BOW;
            }
            @Override public int getAmount(Player p) { return counts == null ? 1 : counts.getStackSize(); }
            @Override public List<String> getDescription(Player p) {
                List<String> lore = new ArrayList<>();
                if (counts != null) {
                    lore.add(ChatColor.WHITE + MenuText.text(p, "ui.players-fighting") + ChatColor.GRAY + ": " + ChatColor.GREEN + counts.getFighting());
                    lore.add(ChatColor.WHITE + MenuText.text(p, "ui.players-in-queue") + ChatColor.GRAY + ": " + ChatColor.GREEN + counts.getQueued());
                }
                return lore;
            }
            @Override public void clicked(Player p, int slot, ClickType click, InventoryView view) {
                p.closeInventory();
                callback.callback(mode);
            }
        };
    }
    @Override
    public String getTitle(Player player) {
        return ChatColor.DARK_GRAY + MenuText.text(player, "ui.choose-mode");
    }

}
