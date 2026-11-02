package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.locale.MenuText;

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

    static boolean isPresetLatency(int latencyMillis) {
        for (int preset : PRESET_LATENCIES) if (preset == latencyMillis) return true;
        return false;
    }

    private final KitType kitType;
    private final BotDifficulty difficulty;
    private final Callback<Integer> callback;

    public SelectBotLatencyMenu(KitType kitType, BotDifficulty difficulty, Callback<Integer> callback) {
        this(kitType, difficulty, callback, () -> {});
    }
    public SelectBotLatencyMenu(KitType kitType, BotDifficulty difficulty, Callback<Integer> callback, Runnable back) {
        super();

        this.kitType = kitType;
        this.difficulty = difficulty;
        this.callback = Preconditions.checkNotNull(callback, "callback");
        setReadOnly(true);

        // Frame the selection row with the menu's black glass placeholders.
        setPlaceholder(true);
    }

    @Override
    public void onClose(Player player, boolean manualClose) {
        InventoryUtils.resetInventoryDelayed(player);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        for (int slot = 0; slot < PRESET_LATENCIES.length; slot++) {
            buttons.put(9 + slot, new SelectBotLatencyButton(
                    kitType,
                    difficulty,
                    PRESET_LATENCIES[slot],
                    callback
            ));
        }

        buttons.put(17, new SelectBotLatencyButton(kitType, difficulty, callback));
        eu.bcz.micetpvp.preference.PreferenceHandler handler = eu.bcz.micetpvp.MicetPvP.getInstance().getPreferenceHandler();
        buttons.put(18, new eu.bcz.micetpvp.preference.PreferenceButton(MenuText.text(player, "ui.skip-this-menu") + (handler.get(player).isShowLatency() ? MenuText.text(player, "ui.off") : MenuText.text(player, "ui.on")),
                handler.get(player).isShowLatency() ? org.bukkit.Material.LEVER : org.bukkit.Material.REDSTONE_TORCH_ON,
                p -> handler.update(p, prefs -> prefs.withLatency(prefs.getLatency(), !prefs.isShowLatency())),
                MenuText.text(player, "ui.applies-to-botduel-and-partybotfight"), MenuText.text(player, "ui.when-enabled-use-the-last-selected-latency-directly")));
        return buttons;
    }
    @Override
    public String getTitle(Player player) {
        return ChatColor.DARK_GRAY + MenuText.text(player, "ui.select-bot-latency");
    }

}
