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

public final class SelectBotDifficultyMenu extends Menu {

    private final KitType kitType;
    private final Callback<BotDifficulty> callback;
    private final boolean reset;

    public SelectBotDifficultyMenu(KitType kitType, Callback<BotDifficulty> callback) {
        this(kitType, callback, true);
    }

    public SelectBotDifficultyMenu(KitType kitType, Callback<BotDifficulty> callback, boolean reset) {
        this(kitType, callback, reset, () -> {});
    }
    public SelectBotDifficultyMenu(KitType kitType, Callback<BotDifficulty> callback, boolean reset, Runnable back) {
        super(ChatColor.DARK_GRAY + "Select Bot Difficulty...");

        this.kitType = Preconditions.checkNotNull(kitType, "kitType");
        this.callback = Preconditions.checkNotNull(callback, "callback");
        this.reset = reset;
        setReadOnly(true);
    }

    @Override
    public void onClose(Player player, boolean manualClose) {
        if (reset) {
            InventoryUtils.resetInventoryDelayed(player);
        }
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();

        buttons.put(2, new SelectBotDifficultyButton(kitType, BotDifficulty.NOOB, callback));
        buttons.put(4, new SelectBotDifficultyButton(kitType, BotDifficulty.NORMAL, callback));
        buttons.put(6, new SelectBotDifficultyButton(kitType, BotDifficulty.PRO, callback));

        return buttons;
    }
}
