package eu.revils.revilspvp.kt.menu.pagination;

import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;

@RequiredArgsConstructor
public final class PageButton extends Button {
    private final int mod;
    private final PaginatedMenu menu;

    @Override
    public void clicked(Player player, int slot, ClickType clickType, InventoryView view) {
        if (clickType == ClickType.RIGHT) {
            new ViewAllPagesMenu(menu).openMenu(player);
        } else if (hasNext(player)) {
            menu.modPage(player, mod);
        } else {
            playFail(player);
            return;
        }
        playNeutral(player);
    }

    private boolean hasNext(Player player) {
        int page = menu.getPage() + mod;
        return page > 0 && page <= menu.getPages(player);
    }

    @Override
    public String getName(Player player) {
        if (!hasNext(player)) return MenuText.text(player, mod > 0 ? "menu.last-page" : "menu.first-page");
        return (mod > 0 ? "§a⟶" : "§c⟵") + "(§e" + (menu.getPage() + mod) + "/§e" + menu.getPages(player) + "§a)";
    }

    @Override public byte getDamageValue(Player player) { return (byte) (hasNext(player) ? 11 : 7); }
    @Override public Material getMaterial(Player player) { return Material.CARPET; }
}
