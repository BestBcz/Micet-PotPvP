package eu.revils.revilspvp.kt.menu.pagination;

import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.entity.Player;

public abstract class PaginatedMenu extends Menu {
    @Getter @Setter private int page = 1;

    @Override
    public String getTitle(Player player) {
        return getPrePaginatedTitle(player) + " - " + page + "/" + getPages(player);
    }

    public void modPage(Player player, int mod) {
        page += mod;
        openMenu(player);
    }

    public int getPages(Player player) {
        int count = getAllPagesButtons(player).size();
        return count == 0 ? 1 : (int) Math.ceil((double) count / getMaxItemsPerPage(player));
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        int limit = getMaxItemsPerPage(player);
        int start = (page - 1) * limit;
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(0, new PageButton(-1, this));
        buttons.put(8, new PageButton(1, this));
        getAllPagesButtons(player).forEach((index, button) -> {
            if (index >= start && index < start + limit) buttons.put(index - start + 9, button);
        });
        Map<Integer, Button> global = getGlobalButtons(player);
        if (global != null) buttons.putAll(global);
        return buttons;
    }

    public int getMaxItemsPerPage(Player player) { return 18; }
    public Map<Integer, Button> getGlobalButtons(Player player) { return null; }
    public abstract String getPrePaginatedTitle(Player player);
    public abstract Map<Integer, Button> getAllPagesButtons(Player player);
}
