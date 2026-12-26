package eu.revils.revilspvp.kt.menu.pagination;

import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

@RequiredArgsConstructor
public final class JumpToPageButton extends Button {
    private final int page;
    private final PaginatedMenu menu;

    @Override public String getName(Player player) { return MenuText.text(player, "menu.page", page); }
    @Override public Material getMaterial(Player player) { return Material.BOOK; }
    @Override public int getAmount(Player player) { return page; }

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        menu.modPage(player, page - menu.getPage());
        playNeutral(player);
    }
}
