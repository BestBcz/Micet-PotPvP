package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.collect.ImmutableList;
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

final class SelectBotDifficultyButton extends Button {

    private final KitType kitType;
    private final BotDifficulty difficulty;
    private final Callback<BotDifficulty> callback;

    SelectBotDifficultyButton(KitType kitType, BotDifficulty difficulty, Callback<BotDifficulty> callback) {
        this.kitType = kitType;
        this.difficulty = difficulty;
        this.callback = callback;
    }

    @Override
    public String getName(Player player) {
        return difficulty.getDisplayName();
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();
        description.add(ChatColor.GRAY + "Kit: " + ChatColor.WHITE + ChatColor.stripColor(kitType.getDisplayName()));
        description.add("");
        description.addAll(ImmutableList.copyOf(difficulty.getDescription()));
        description.add("");
        description.add(ChatColor.GREEN.toString() + ChatColor.BOLD + "CLICK " + ChatColor.GREEN + "to select");
        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return difficulty.getMaterial();
    }

    @Override
    public byte getDamageValue(Player player) {
        return difficulty.getData();
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        callback.callback(difficulty);
    }
}
