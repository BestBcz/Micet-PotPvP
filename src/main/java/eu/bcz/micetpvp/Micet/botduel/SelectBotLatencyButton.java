package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

final class SelectBotLatencyButton extends Button {

    private final KitType kitType;
    private final BotDifficulty difficulty;
    private final Integer latencyMillis;
    private final Callback<Integer> callback;

    SelectBotLatencyButton(KitType kitType, BotDifficulty difficulty, int latencyMillis,
            Callback<Integer> callback) {
        this.kitType = kitType;
        this.difficulty = difficulty;
        this.latencyMillis = latencyMillis;
        this.callback = callback;
    }

    SelectBotLatencyButton(KitType kitType, BotDifficulty difficulty, Callback<Integer> callback) {
        this.kitType = kitType;
        this.difficulty = difficulty;
        this.latencyMillis = null;
        this.callback = callback;
    }

    @Override
    public String getName(Player player) {
        if (latencyMillis == null) {
            return ChatColor.AQUA + MenuText.text(player, "ui.custom-latency") + (isSelected(player)
                    ? MenuText.text(player, "ui.last-selected") + savedLatency(player) + "ms)" : "");
        }
        return ChatColor.AQUA.toString() + latencyMillis + "ms" +
                (isSelected(player) ? MenuText.text(player, "ui.last-selected-2") : "");
    }

    private int savedLatency(Player player) {
        return eu.bcz.micetpvp.MicetPvP.getInstance().getPreferenceHandler().get(player).getLatency();
    }

    private boolean isSelected(Player player) {
        int saved = savedLatency(player);
        return latencyMillis == null ? !SelectBotLatencyMenu.isPresetLatency(saved) : latencyMillis == saved;
    }

    @Override
    public ItemStack getButtonItem(Player player) {
        ItemStack item = super.getButtonItem(player);
        if (isSelected(player)) item.addUnsafeEnchantment(Enchantment.DURABILITY, 1);
        return item;
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();
        description.add(ChatColor.GRAY + MenuText.text(player, "ui.last-selected-3") + eu.bcz.micetpvp.MicetPvP.getInstance().getPreferenceHandler().get(player).getLatency() + "ms");
        if (kitType != null) description.add(ChatColor.GRAY + MenuText.text(player, "ui.kit-2") + ChatColor.WHITE
                + ChatColor.stripColor(kitType.getDisplayName()));
        if (difficulty != null) description.add(ChatColor.GRAY + MenuText.text(player, "ui.difficulty") + ChatColor.WHITE
                + MenuText.text(player, "menu.bot-" + difficulty.getId() + "-name"));
        description.add("");

        if (latencyMillis == null) {
            description.add(ChatColor.GRAY + MenuText.text(player, "ui.enter-a-custom-value-in-chat"));
        } else {
            description.add(ChatColor.GRAY + MenuText.text(player, "ui.bot-latency") + ChatColor.WHITE + latencyMillis + "ms");
        }

        description.add("");
        description.add(ChatColor.AQUA.toString() + ChatColor.BOLD + MenuText.text(player, "ui.click") + ChatColor.AQUA + MenuText.text(player, "ui.to-select"));
        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.PAPER;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        player.closeInventory();

        if (latencyMillis == null) {
            BotLatencyInputListener.getInstance().beginInput(player, kitType, difficulty, callback);
            return;
        }

        callback.callback(latencyMillis);
    }
}
