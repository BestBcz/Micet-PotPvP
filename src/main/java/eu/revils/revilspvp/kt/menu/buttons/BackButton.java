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
public final class BackButton extends Button {
    private final Callback<Player> callback;

    @Override public Material getMaterial(Player player) { return Material.BED; }
    @Override public String getName(Player player) { return MenuText.text(player, "menu.back"); }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        playNeutral(player);
        player.closeInventory();
        callback.callback(player);
    }
}
