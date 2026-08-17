package eu.bcz.micetpvp.Micet.botduel;

import com.google.common.base.Preconditions;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.util.InventoryUtils;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

public final class SelectBotLatencyMenu extends Menu {

    private static final int[] PRESET_LATENCIES = { 0, 20, 40, 60, 80, 100, 140 };

    private final KitType kitType;
    private final BotDifficulty difficulty;
    private final Callback<Integer> callback;

    public SelectBotLatencyMenu(KitType kitType, BotDifficulty difficulty, Callback<Integer> callback) {
        super(ChatColor.DARK_GRAY + "Select Bot Latency...");

        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.difficulty = Preconditions.checkNotNull(difficulty, "difficulty");
        this.callback = Preconditions.checkNotNull(callback, "callback");

        // Slot 8 (index 7) is intentionally left empty.
        setPlaceholder(false);
    }

    @Override
    public void onClose(Player player, boolean manualClose) {
        InventoryUtils.resetInventoryDelayed(player);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        for (int slot = 0; slot < PRESET_LATENCIES.length; slot++) {
            buttons.put(slot, new SelectBotLatencyButton(
                    kitType,
                    difficulty,
                    PRESET_LATENCIES[slot],
                    callback
            ));
        }

        buttons.put(8, new SelectBotLatencyButton(kitType, difficulty, callback));
        return buttons;
    }
}
