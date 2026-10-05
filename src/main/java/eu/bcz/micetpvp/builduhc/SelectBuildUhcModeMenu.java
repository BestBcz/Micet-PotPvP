package eu.bcz.micetpvp.builduhc;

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
        super(ChatColor.DARK_GRAY + "选择 BuildUHC 玩法...");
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
                return ChatColor.AQUA + (mode == BuildUhcMode.NORMAL ? "正常模式" : "BowBoost 模式");
            }
            @Override public Material getMaterial(Player p) {
                return mode == BuildUhcMode.NORMAL ? Material.PAPER : Material.BOW;
            }
            @Override public int getAmount(Player p) { return counts == null ? 1 : counts.getStackSize(); }
            @Override public List<String> getDescription(Player p) {
                List<String> lore = new ArrayList<>();
                lore.add(ChatColor.GRAY + (mode == BuildUhcMode.NORMAL
                        ? "原有 BuildUHC 规则，不允许箭矢自射。" : "允许自己的箭造成伤害和击退。"));
                if (counts != null) {
                    lore.add(ChatColor.WHITE + "Players Fighting" + ChatColor.GRAY + ": " + ChatColor.GREEN + counts.getFighting());
                    lore.add(ChatColor.WHITE + "Players In Queue" + ChatColor.GRAY + ": " + ChatColor.GREEN + counts.getQueued());
                }
                return lore;
            }
            @Override public void clicked(Player p, int slot, ClickType click, InventoryView view) {
                p.closeInventory();
                callback.callback(mode);
            }
        };
    }
}
