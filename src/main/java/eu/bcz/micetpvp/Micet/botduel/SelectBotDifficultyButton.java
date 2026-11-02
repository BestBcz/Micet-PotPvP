package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.locale.MenuText;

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
        return org.bukkit.ChatColor.getLastColors(difficulty.getDisplayName())
                + MenuText.text(player, "menu.bot-" + difficulty.getId() + "-name");
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = new ArrayList<>();
        description.add(ChatColor.GRAY + MenuText.text(player, "ui.kit-2") + ChatColor.WHITE + ChatColor.stripColor(kitType.getDisplayName()));
        description.add("");
        description.addAll(MenuText.lines(player, "menu.bot-" + difficulty.getId() + "-line1", "menu.bot-" + difficulty.getId() + "-line2"));
        description.add("");
        description.add(ChatColor.AQUA.toString() + ChatColor.BOLD + MenuText.text(player, "ui.click") + ChatColor.AQUA + MenuText.text(player, "ui.to-select"));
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
