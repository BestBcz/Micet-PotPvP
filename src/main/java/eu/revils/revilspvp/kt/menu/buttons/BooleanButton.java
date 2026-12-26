package eu.revils.revilspvp.kt.menu.buttons;

import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.util.Callback;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

@RequiredArgsConstructor
public final class BooleanButton extends Button {
    private final boolean confirm;
    private final Callback<Boolean> callback;

    @Override public Material getMaterial(Player player) { return Material.WOOL; }
    @Override public byte getDamageValue(Player player) { return (byte) (confirm ? 5 : 14); }

    @Override
    public String getName(Player player) {
        return MenuText.text(player, confirm ? "menu.confirm" : "menu.cancel");
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        if (confirm) playSuccess(player);
        else playFail(player);
        player.closeInventory();
        callback.callback(confirm);
    }
}
