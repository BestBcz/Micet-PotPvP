package eu.revils.revilspvp.kittype.menu.select;

import com.google.common.base.Preconditions;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.party.Party;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kt.util.Callback;
import eu.revils.revilspvp.util.InventoryUtils;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

public final class SelectKitTypeMenu extends Menu {

    private final boolean reset;
    private final Callback<KitType> callback;
    private final Predicate<KitType> filter;

    public SelectKitTypeMenu(Callback<KitType> callback, String title) {
        this(callback, true, title);
    }

    public SelectKitTypeMenu(Callback<KitType> callback, boolean reset, String title) {
        this(callback, reset, title, kitType -> true);
    }

    public SelectKitTypeMenu(Callback<KitType> callback, String title, Predicate<KitType> filter) {
        this(callback, true, title, filter);
    }

    public SelectKitTypeMenu(Callback<KitType> callback, boolean reset, String title, Predicate<KitType> filter) {
        super(ChatColor.DARK_GRAY + title);

        this.callback = Preconditions.checkNotNull(callback, "callback");
        this.reset = reset;
        this.filter = Preconditions.checkNotNull(filter, "filter");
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
        int index = 0;

        for (KitType kitType : KitType.getAllTypes()) {
            if (!player.isOp() && kitType.isHidden()) {
                continue;
            }
            if (!filter.test(kitType)) {
                continue;
            }

            buttons.put(index++, new KitTypeButton(kitType, callback));
        }

        Party party = RevilsPvP.getInstance().getPartyHandler().getParty(player);
        if (party != null && filter.test(KitType.teamFight)) {
            buttons.put(8, new KitTypeButton(KitType.teamFight, callback));
        }

        return buttons;
    }

}
