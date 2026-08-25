package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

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
            return ChatColor.AQUA + "Custom Latency";
        }
        return ChatColor.AQUA.toString() + latencyMillis + "ms";
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();
        description.add(ChatColor.GRAY + "Kit: " + ChatColor.WHITE
                + ChatColor.stripColor(kitType.getDisplayName()));
        description.add(ChatColor.GRAY + "Difficulty: " + ChatColor.WHITE
                + difficulty.getFormattedName());
        description.add("");

        if (latencyMillis == null) {
            description.add(ChatColor.GRAY + "Enter a custom value in chat.");
        } else {
            description.add(ChatColor.GRAY + "Bot latency: " + ChatColor.WHITE + latencyMillis + "ms");
        }

        description.add("");
        description.add(ChatColor.AQUA.toString() + ChatColor.BOLD + "CLICK " + ChatColor.AQUA + "to select");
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
