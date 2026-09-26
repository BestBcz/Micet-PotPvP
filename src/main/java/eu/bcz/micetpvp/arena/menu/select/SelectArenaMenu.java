package eu.bcz.micetpvp.arena.menu.select;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.preference.*;
import eu.revils.revilspvp.kt.menu.*;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.function.*;
public class SelectArenaMenu extends Menu {
    private final KitType kit;
    private final IntSupplier participants;
    private final BooleanSupplier valid;
    private final Callback<Set<String>> callback;
    private final Runnable back;
    private MapSelectionDraft draft;
    private int page;
    public SelectArenaMenu(KitType kit, Callback<Set<String>> callback, String title) {
        this(kit, () -> -1, () -> true, callback, () -> {}, title);
    }
    public SelectArenaMenu(KitType kit, IntSupplier participants, BooleanSupplier valid,
            Callback<Set<String>> callback, Runnable back, String title) {
        super(ChatColor.DARK_GRAY + title);
        this.kit = kit; this.participants = participants; this.valid = valid; this.callback = callback; this.back = back;
        setReadOnly(true);
    }
    @Override public int size(Map<Integer, ? extends Button> buttons) { return 54; }
    @Override public Map<Integer, Button> getButtons(Player player) {
        Set<String> available = PreferenceFlow.available(kit, participants.getAsInt());
        if (draft == null) {
            PlayerPreferences preferences = MicetPvP.getInstance().getPreferenceHandler().get(player);
            draft = new MapSelectionDraft(preferences, kit.getId(), available);
        }
        page = Math.min(page, Math.max(0, (available.size() - 1) / MapSelectionDraft.PAGE_SIZE));
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(0, new PreferenceButton("全部取消选定", Material.REDSTONE_BLOCK, p -> draft.clear()));
        buttons.put(8, new PreferenceButton("全部选定", Material.EMERALD_BLOCK, p -> draft.selectAll(available)));
        int slot = 9;
        for (String name : MapSelectionDraft.page(available, page)) {
            boolean checked = draft.contains(name);
            buttons.put(slot++, new PreferenceButton(name, checked ? Material.MAP : Material.EMPTY_MAP,
                    p -> draft.toggle(name),
                    checked ? ChatColor.GREEN + "已选定" : ChatColor.GRAY + "未选定"));
        }
        buttons.put(45, new PreferenceButton("不再显示: " + (draft.isHidden() ? "开启" : "关闭"),
                draft.isHidden() ? Material.REDSTONE_TORCH_ON : Material.LEVER, p -> draft.toggleHidden(),
                ChatColor.GRAY + "仅影响当前模式"));
        if (page > 0) buttons.put(47, new PreferenceButton("上一页", Material.ARROW, p -> page--));
        buttons.put(49, new PreferenceButton("返回", Material.ARROW, p -> { p.closeInventory(); back.run(); }));
        if ((page + 1) * MapSelectionDraft.PAGE_SIZE < available.size()) buttons.put(51, new PreferenceButton("下一页", Material.ARROW, p -> page++));
        buttons.put(53, new PreferenceButton("确认", Material.DIAMOND, p -> {
            if (!valid.getAsBoolean()) return;
            Set<String> current = PreferenceFlow.available(kit, participants.getAsInt());
            Set<String> range = draft.range(current);
            if (range.isEmpty()) { p.sendMessage(ChatColor.RED + "必须至少选择一张有效地图，请重新选择。"); return; }
            if (!MicetPvP.getInstance().getPreferenceHandler().update(p, preferences -> draft.confirm(preferences, current))) return;
            p.closeInventory(); callback.callback(PlayerPreferences.snapshot(range));
        }));
        return buttons;
    }
}
