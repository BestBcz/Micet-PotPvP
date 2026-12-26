package eu.revils.revilspvp.kt.menu.pagination;

import eu.bcz.micetpvp.locale.MenuText;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import eu.revils.revilspvp.kt.menu.buttons.BackButton;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;

@RequiredArgsConstructor
public final class ViewAllPagesMenu extends Menu {
    private final PaginatedMenu menu;

    @Override
    public String getTitle(Player player) {
        return MenuText.text(player, "menu.jump-page");
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(0, new BackButton(menu::openMenu));
        int index = 10;
        int pages = menu.getPages(player);
        for (int i = 1; i <= pages; i++) {
            buttons.put(index++, new JumpToPageButton(i, menu));
            if ((index - 8) % 9 == 0) index += 2;
        }
        return buttons;
    }
}
