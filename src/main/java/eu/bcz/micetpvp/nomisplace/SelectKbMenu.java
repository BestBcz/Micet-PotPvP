package eu.bcz.micetpvp.nomisplace;

import eu.bcz.micetpvp.locale.MenuText;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

import java.util.HashMap;
import java.util.Map;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** A single row: three queue presets, or four choices for private matches. */
public final class SelectKbMenu extends Menu {
    private final Callback<KbSelection> callback;
    private final Function<KbSelection, KbQueuePopulation> population;

    public SelectKbMenu(Callback<KbSelection> callback) {
        this(callback, null);
    }

    public SelectKbMenu(Callback<KbSelection> callback,
            Function<KbSelection, KbQueuePopulation> population) {
        super();
        this.callback = callback;
        this.population = population;
        setReadOnly(true);
        setPlaceholder(true);
    }

    @Override public int size(Map<Integer, ? extends Button> buttons) { return 9; }

    @Override public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        if (population != null) {
            buttons.put(2, button(KbSelection.MINEHQ));
            buttons.put(4, button(KbSelection.MMC));
            buttons.put(6, button(KbSelection.MMC_UNVERSIONED));
            return buttons;
        }
        buttons.put(1, button(KbSelection.MINEHQ));
        buttons.put(3, button(KbSelection.MMC));
        buttons.put(5, button(KbSelection.MMC_UNVERSIONED));
        buttons.put(7, new Button() {
            @Override public String getName(Player p) { return ChatColor.AQUA + MenuText.text(p, "ui.custom-kb"); }
            @Override public Material getMaterial(Player p) { return Material.PAPER; }
            @Override public void clicked(Player p, int slot, ClickType click, InventoryView view) {
                p.closeInventory();
                KbInputListener.getInstance().begin(p, callback);
            }
        });
        return buttons;
    }

    private Button button(String name) {
        KbSelection selection = KbSelection.preset(name);
        KbQueuePopulation counts = population == null ? null : population.apply(selection);
        return new Button() {
            @Override public String getName(Player p) { return ChatColor.AQUA + name; }
            @Override public Material getMaterial(Player p) { return Material.PAPER; }
            @Override public int getAmount(Player p) { return counts == null ? 1 : counts.getStackSize(); }
            @Override public List<String> getDescription(Player p) {
                return counts == null ? Collections.emptyList() : Arrays.asList(
                        ChatColor.WHITE + " ",
                        ChatColor.WHITE + MenuText.text(p, "ui.players-fighting") + ChatColor.GRAY + ": " + ChatColor.GREEN + counts.getFighting(),
                        ChatColor.WHITE + MenuText.text(p, "ui.players-in-queue") + ChatColor.GRAY + ": " + ChatColor.GREEN + counts.getQueued(),
                        ChatColor.WHITE + "");
            }
            @Override public void clicked(Player p, int slot, ClickType click, InventoryView view) {
                if (selection.resolve() == null) {
                    p.sendMessage(ChatColor.RED + "KB profile '" + name + "' is missing. Match not started.");
                    return;
                }
                p.closeInventory();
                callback.callback(selection);
            }
        };
    }
    @Override
    public String getTitle(Player player) {
        return ChatColor.DARK_GRAY + MenuText.text(player, "ui.select-nomisplace-kb");
    }

}
