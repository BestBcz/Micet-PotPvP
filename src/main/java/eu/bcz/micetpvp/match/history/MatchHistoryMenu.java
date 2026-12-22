package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.menu.Button;
import eu.revils.revilspvp.kt.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.InventoryView;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MatchHistoryMenu extends Menu {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Shanghai"));
    private final List<MatchHistoryRecord> records;

    public MatchHistoryMenu(List<MatchHistoryRecord> records) {
        super();
        this.records = new ArrayList<>(records);
        setReadOnly(true);
        setAutoUpdate(false);
    }

    @Override
    public int size(Map<Integer, ? extends Button> buttons) { return MatchHistoryRecord.LIMIT; }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        for (MatchHistoryRecord record : records) {
            if (record.getExpiresAt() <= System.currentTimeMillis()) continue;
            if (buttons.size() >= MatchHistoryRecord.LIMIT) break;
            buttons.put(buttons.size(), new Button() {
                @Override public Material getMaterial(Player viewer) { return Material.PAPER; }
                @Override public String getName(Player viewer) { return ChatColor.AQUA + record.description(); }
                @Override public List<String> getDescription(Player viewer) {
                    long seconds = Math.max(0, (record.getEndedAt() - record.getStartedAt()) / 1000);
                    return Arrays.asList(
                            ChatColor.GRAY + MenuText.text(viewer, "ui.time") + ChatColor.WHITE + TIME.format(Instant.ofEpochMilli(record.getEndedAt())),
                            ChatColor.GRAY + MenuText.text(viewer, "ui.mode-2") + ChatColor.WHITE + formatKitName(record)
                                    + (record.isRanked() ? MenuText.text(viewer, "ui.ranked-2") : MenuText.text(viewer, "ui.unranked-2")),
                            ChatColor.GRAY + MenuText.text(viewer, "ui.result") + ChatColor.WHITE + MenuText.text(viewer, record.getWinnerTeam() < 0 ? "menu.result-draw"
                                    : record.getTeams().get(record.getWinnerTeam()).contains(viewer.getUniqueId()) ? "menu.result-win" : "menu.result-loss"),
                            ChatColor.GRAY + MenuText.text(viewer, "ui.duration") + ChatColor.WHITE + String.format("%02d:%02d", seconds / 60, seconds % 60),
                            ChatColor.GRAY + MenuText.text(viewer, "ui.expires") + ChatColor.WHITE + TIME.format(Instant.ofEpochMilli(record.getExpiresAt())),
                            "", ChatColor.YELLOW + MenuText.text(viewer, "ui.click-to-view-match-data"));
                }
                @Override public void clicked(Player viewer, int slot, ClickType click, InventoryView view) {
                    MicetPvP.getInstance().getMatchHistoryService().openRecord(viewer, record.getMatchId(), viewer.getUniqueId());
                }
            });
        }
        if (buttons.isEmpty()) {
            buttons.put(13, Button.placeholder(Material.PAPER, ChatColor.GRAY + MenuText.text(player, "ui.no-match-history-yet")));
        }
        return buttons;
    }
    private static String formatKitName(MatchHistoryRecord record) {
        String name = record.getKitName() == null ? "" : record.getKitName();
        if (record.getKitId() == null) {
            return name;
        }
        KitType kit = KitType.byId(record.getKitId());
        if (kit != null && kit.isBeta()) {
            return name + KitType.BETA_MENU_SUFFIX + ChatColor.WHITE;
        }
        return name;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.AQUA + MenuText.text(player, "ui.match-history");
    }

}
