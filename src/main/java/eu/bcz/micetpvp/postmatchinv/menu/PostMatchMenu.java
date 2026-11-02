package eu.bcz.micetpvp.postmatchinv.menu;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.history.MatchHistoryRecord;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public final class PostMatchMenu extends Menu {

    private final PostMatchPlayer target;
    private final MatchHistoryRecord record;

    public PostMatchMenu(MatchHistoryRecord record, UUID target) {
        super();
        this.record = record;
        this.target = Preconditions.checkNotNull(record.getPlayers().get(target), "target");
        setReadOnly(true);
        setAutoUpdate(false);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        int x = 0;
        int y = 0;

        List<ItemStack> targetInv = new ArrayList<>(Arrays.asList(target.getInventory()));

        // we want the hotbar (the first 9 items) to be at the bottom (end),
        // not the top (start) of the list, so we rotate them.
        for (int i = 0; i < 9; i++) {
            targetInv.add(targetInv.remove(0));
        }

        for (ItemStack inventoryItem : targetInv) {
            buttons.put(getSlot(x, y), Button.fromItem(inventoryItem));

            if (x++ > 7) {
                x = 0;
                y++;
            }
        }

        x = 3; // start armor backwards, helm first

        for (ItemStack armorItem : target.getArmor()) {
            buttons.put(getSlot(x--, y), Button.fromItem(armorItem));
        }

        y++; // advance line for status buttons

        int position = 0;
        buttons.put(getSlot(position++, y), new PostMatchHealthButton(target.getHealth()));
        buttons.put(getSlot(position++, y), new PostMatchFoodLevelButton(target.getHunger()));
        buttons.put(getSlot(position++, y), new PostMatchPotionEffectsButton(target.getPotionEffects()));

        HealingMethod healingMethod = target.getHealingMethodUsed();

        if (healingMethod != null) {
            int count = healingMethod.count(targetInv.toArray(new ItemStack[targetInv.size()]));
            buttons.put(getSlot(position++, y),
                    new PostMatchHealsLeftButton(target.getLastUsername(), healingMethod, count, target.getMissedPots()));
        }

        buttons.put(getSlot(position++, y),
                new PostMatchStatisticsButton(target));
        if (record.getPlayers().size() > 1) {
            buttons.put(getSlot(8, y), new PostMatchSwapTargetButton(record, record.nextPlayer(target.getPlayerUuid())));
        }
        buttons.put(getSlot(7, y), new Button() {
            @Override public String getName(Player viewer) { return org.bukkit.ChatColor.GREEN + MenuText.text(viewer, "ui.back-to-match-history"); }
            @Override public org.bukkit.Material getMaterial(Player viewer) { return org.bukkit.Material.ARROW; }
            @Override public void clicked(Player viewer, int slot, org.bukkit.event.inventory.ClickType click,
                                          org.bukkit.inventory.InventoryView view) {
                MicetPvP.getInstance().getMatchHistoryService().openHistory(viewer);
            }
        });

        return buttons;
    }

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "ui.inventory-of") + target.getLastUsername();
    }

}
