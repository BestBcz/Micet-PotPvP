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
        setAutoUpdate(true);
        // Never close/reopen the inventory on click (which resets the client cursor to center);
        // ShopItemButton refreshes the open container in place immediately after each purchase.
        setUpdateAfterClick(false);
    }

    @Override
    public boolean acceptsShiftClickedItem(Player player, org.bukkit.inventory.ItemStack itemStack) {
        return false;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.AQUA + "Item Shop";
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) {
        return 54;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(3, new LivesBalanceButton());
        for (EmeraldRushShopItem item : EmeraldRushShopItem.values()) {
            buttons.put(item.getSlot(), new ShopItemButton(item));
        }
        return buttons;
    }

    private final class LivesBalanceButton extends Button {
        @Override
        public String getName(Player player) {
            MatchTeam team = match.getTeam(player.getUniqueId());
            int total = data.getTotalBuyingPower(player, team);
            return ChatColor.AQUA + "Lives" + ChatColor.GRAY + ": " + ChatColor.WHITE + total;
        }

        @Override
        public List<String> getDescription(Player player) {
            MatchTeam team = match.getTeam(player.getUniqueId());
            int emeralds = data.countInventoryEmeralds(player);
            int respawns = data.getSpendableRespawns(team);
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + "Purchasing items can");
            lore.add(ChatColor.GRAY + "spend your extra lives.");
            lore.add("");
            lore.add(ChatColor.GRAY + "▪ " + ChatColor.AQUA + emeralds + ChatColor.WHITE + (emeralds == 1 ? " Emerald" : " Emeralds"));
            lore.add(ChatColor.GRAY + "▪ " + ChatColor.AQUA + respawns + ChatColor.WHITE + (respawns == 1 ? " Respawn" : " Respawns"));
            return lore;
        }

        @Override
        public Material getMaterial(Player player) {
            return Material.PAPER;
        }

        @Override
        public int getAmount(Player player) {
            MatchTeam team = match.getTeam(player.getUniqueId());
            int total = data.getTotalBuyingPower(player, team);
            return Math.min(64, Math.max(1, total));
        }
    }

    private final class ShopItemButton extends Button {
        private final EmeraldRushShopItem item;

        private ShopItemButton(EmeraldRushShopItem item) {
            this.item = item;
        }

        @Override
        public String getName(Player player) {
            int lockRemaining = data.getUnlockRemainingSeconds(item);
            if (lockRemaining > 0) {
                return ChatColor.GRAY + item.getDisplayName();
            }
            boolean affordable = data.canAfford(player, item);
            return (affordable ? ChatColor.AQUA : ChatColor.RED) + item.getDisplayName();
        }

        @Override
        public List<String> getDescription(Player player) {
            List<String> lore = new ArrayList<>();
            int lockRemaining = data.getUnlockRemainingSeconds(item);
            if (lockRemaining > 0) {
                int mins = lockRemaining / 60;
                int secs = lockRemaining % 60;
                lore.add(ChatColor.RED + "Available in: " + ChatColor.WHITE
                        + String.format("%02d:%02d", mins, secs));
                return lore;
            }

            int cost = item.getCost();
            String unit = cost == 1 ? "Life" : "Lives";
            lore.add(ChatColor.GRAY + "Cost: " + ChatColor.AQUA + cost + " " + unit);

            EmeraldRushMatchData.ArmorTier upgrade = item.getArmorUpgradeTier();
            if (upgrade != null && data.getArmorTier(player).ordinal() >= upgrade.ordinal()) {
                lore.add("");
                lore.add(ChatColor.GRAY + "Already unlocked.");
            } else if (data.canAfford(player, item)) {
                lore.add("");
                lore.add(ChatColor.AQUA + "Click to purchase!");
            } else {
                lore.add("");
                lore.add(ChatColor.RED + "Not enough lives!");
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
            refreshInPlace(player);
        }
    }
}
