package eu.bcz.micetpvp.arena.menu.select;

import eu.bcz.micetpvp.locale.MenuText;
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
        super(title);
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
        buttons.put(0, new PreferenceButton(MenuText.text(player, "ui.deselect-all"), Material.REDSTONE_BLOCK, p -> draft.clear()));
        buttons.put(8, new PreferenceButton(MenuText.text(player, "ui.select-all"), Material.EMERALD_BLOCK, p -> draft.selectAll(available)));
        int slot = 9;
        for (String name : MapSelectionDraft.page(available, page)) {
            boolean checked = draft.contains(name);
            buttons.put(slot++, new PreferenceButton(name, checked ? Material.MAP : Material.EMPTY_MAP,
                    p -> draft.toggle(name),
                    checked ? ChatColor.GREEN + MenuText.text(player, "ui.selected") : ChatColor.GRAY + MenuText.text(player, "ui.not-selected")));
        }
        buttons.put(45, new PreferenceButton(MenuText.text(player, "ui.skip-this-menu") + (draft.isHidden() ? MenuText.text(player, "ui.on") : MenuText.text(player, "ui.off")),
                draft.isHidden() ? Material.REDSTONE_TORCH_ON : Material.LEVER, p -> draft.toggleHidden(),
                ChatColor.GRAY + MenuText.text(player, "ui.only-affects-the-current-mode")));
        if (page > 0) buttons.put(47, new PreferenceButton(MenuText.text(player, "ui.previous-page"), Material.ARROW, p -> page--));
        buttons.put(49, new PreferenceButton(MenuText.text(player, "ui.back"), Material.ARROW, p -> { p.closeInventory(); back.run(); }));
        if ((page + 1) * MapSelectionDraft.PAGE_SIZE < available.size()) buttons.put(51, new PreferenceButton(MenuText.text(player, "ui.next-page"), Material.ARROW, p -> page++));
        buttons.put(53, new PreferenceButton(MenuText.text(player, "ui.confirm"), Material.DIAMOND, p -> {
            if (!valid.getAsBoolean()) return;
            Set<String> current = PreferenceFlow.available(kit, participants.getAsInt());
            Set<String> range = draft.range(current);
            if (range.isEmpty()) { p.sendMessage(ChatColor.RED + "必须至少选择一张有效地图，请重新选择。"); return; }
            if (!MicetPvP.getInstance().getPreferenceHandler().update(p, preferences -> draft.confirm(preferences, current))) return;
            p.closeInventory(); callback.callback(PlayerPreferences.snapshot(range));
        }));
        return buttons;
    }
    @Override public String getTitle(Player player) { return ChatColor.DARK_GRAY + super.getTitle(player); }
}
