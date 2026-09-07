package eu.bcz.micetpvp.match.history;

import eu.bcz.micetpvp.MicetPvP;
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
        super(ChatColor.AQUA + "Match History 比赛记录");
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
                            ChatColor.GRAY + "时间: " + ChatColor.WHITE + TIME.format(Instant.ofEpochMilli(record.getEndedAt())),
                            ChatColor.GRAY + "模式: " + ChatColor.WHITE + record.getKitName()
                                    + (record.isRanked() ? " (排位)" : " (非排位)"),
                            ChatColor.GRAY + "结果: " + ChatColor.WHITE + record.result(viewer.getUniqueId()),
                            ChatColor.GRAY + "时长: " + ChatColor.WHITE + String.format("%02d:%02d", seconds / 60, seconds % 60),
                            ChatColor.GRAY + "到期: " + ChatColor.WHITE + TIME.format(Instant.ofEpochMilli(record.getExpiresAt())),
                            "", ChatColor.YELLOW + "点击查看比赛数据");
                }
                @Override public void clicked(Player viewer, int slot, ClickType click, InventoryView view) {
                    MicetPvP.getInstance().getMatchHistoryService().openRecord(viewer, record.getMatchId(), viewer.getUniqueId());
                }
            });
        }
        if (buttons.isEmpty()) {
            buttons.put(13, Button.placeholder(Material.PAPER, ChatColor.GRAY + "暂无比赛记录"));
        }
        return buttons;
    }
}
