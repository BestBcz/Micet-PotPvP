package eu.bcz.micetpvp.emeraldrush;

import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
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
 * 6-row Item Shop GUI opened when right-clicking the base Shop Villager in Emerald Rush.
 */
public final class EmeraldRushShopMenu extends Menu {

    private final Match match;
    private final EmeraldRushMatchData data;

    public EmeraldRushShopMenu(Match match, EmeraldRushMatchData data) {
        super();
        this.match = match;
        this.data = data;
        setUpdateAfterClick(true);
    }

    @Override
    public String getTitle(Player player) {
        MatchTeam team = match.getTeam(player.getUniqueId());
        int lives = data.getLives(team);
        if (lives > 0) {
            return ChatColor.DARK_GREEN + "Emerald Rush Shop " + ChatColor.GRAY + "(Lives: " + lives + ")";
        }
        int emeralds = data.countInventoryEmeralds(player);
        return ChatColor.DARK_GREEN + "Emerald Rush Shop " + ChatColor.GRAY + "(Emeralds: " + emeralds + ")";
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 54;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        for (EmeraldRushShopItem item : EmeraldRushShopItem.values()) {
            buttons.put(item.getSlot(), new ShopItemButton(item));
        }
        return buttons;
    }

    private final class ShopItemButton extends Button {
        private final EmeraldRushShopItem item;

        private ShopItemButton(EmeraldRushShopItem item) {
            this.item = item;
        }

        @Override
        public String getName(Player player) {
            boolean affordable = data.canAfford(player, item);
            return (affordable ? ChatColor.GREEN : ChatColor.RED) + item.getDisplayName();
        }

        @Override
        public List<String> getDescription(Player player) {
            MatchTeam team = match.getTeam(player.getUniqueId());
            int lives = data.getLives(team);
            int cost = item.getCost();
            String unit = lives > 0 ? (cost == 1 ? "Life" : "Lives") : (cost == 1 ? "Emerald" : "Emeralds");

            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + item.getDescription());
            lore.add("");
            lore.add(ChatColor.GRAY + "Cost: " + ChatColor.GREEN + cost + " " + unit);

            EmeraldRushMatchData.ArmorTier upgrade = item.getArmorUpgradeTier();
            if (upgrade != null && data.getArmorTier(player).ordinal() >= upgrade.ordinal()) {
                lore.add("");
                lore.add(ChatColor.YELLOW + "Already unlocked!");
            } else if (data.canAfford(player, item)) {
                lore.add("");
                lore.add(ChatColor.YELLOW + "Click to purchase!");
            } else {
                lore.add("");
                lore.add(ChatColor.RED + "Not enough " + unit.toLowerCase() + "!");
            }
            return lore;
        }

        @Override
        public Material getMaterial(Player player) {
            return item.getIconMaterial();
        }

        @Override
        public byte getDamageValue(Player player) {
            return (byte) item.getIconData();
        }

        @Override
        public int getAmount(Player player) {
            return Math.min(64, Math.max(1, item.getIconAmount()));
        }

        @Override
        public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
            data.purchaseItem(player, item);
        }
    }
}
