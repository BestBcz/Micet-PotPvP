package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import me.activated.core.plugin.AquaCoreAPI;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import java.nio.file.Files;

/** New batches share Aqua's audit service. Existing Micet batches keep their original scope. */
public final class BotStatisticsCommand {
    private static boolean legacy(String id) {
        if (!java.util.UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException("Invalid audit ID");
        java.nio.file.Path folder = MicetPvP.getInstance().getDataFolder().toPath().resolve("bot-statistics-audits");
        return Files.exists(folder.resolve(id + ".jsonl")) || Files.exists(folder.resolve(id + ".result.json"));
    }
    private static void unified(CommandSender sender, Runnable job) {
        Bukkit.getScheduler().runTaskAsynchronously(MicetPvP.getInstance(), () -> {
            try {
                if (!AquaCoreAPI.isRegistered()) throw new IllegalStateException("AquaCore unavailable");
                job.run();
            } catch (RuntimeException | LinkageError error) {
                sender.sendMessage(ChatColor.RED + "联合清理未完成：" + error.getMessage());
                MicetPvP.getInstance().getLogger().warning("Unified bot cleanup failed: " + error.getClass().getSimpleName());
            }
        });
    }
    @Command(names = {"botstats audit", "botstats cleanup"}, permission = "op")
    public static void audit(CommandSender sender) {
        sender.sendMessage(ChatColor.YELLOW + "正在生成 AquaCore 与 MicetPvP 的联合候选名单，不删除数据。");
        unified(sender, () -> {
            Document report = Document.parse(AquaCoreAPI.INSTANCE.auditBotData());
            sender.sendMessage(ChatColor.YELLOW + "候选 " + report.get("count") + "，冲突跳过 " + report.get("conflicts"));
            sender.sendMessage(ChatColor.GRAY + "完整名单：" + report.getString("report"));
            sender.sendMessage(ChatColor.YELLOW + "/botstats show " + report.getString("id") + " 1");
            sender.sendMessage(ChatColor.YELLOW + "审核整批后：/botstats apply " + report.getString("id"));
        });
    }
    @Command(names = {"botstats show"}, permission = "op")
    public static void show(CommandSender sender, @Param(name = "audit-id") String id, @Param(name = "page", defaultValue = "1") int page) {
        if (page < 1 || page > Integer.MAX_VALUE / 20) { sender.sendMessage(ChatColor.RED + "页码必须为正数。"); return; }
        if (legacy(id)) {
            MicetPvP.getInstance().getMatchWinService().showHistoricalBotAudit(id, page, rows -> rows.forEach(row -> sender.sendMessage(row.toJson())), error -> sender.sendMessage(ChatColor.RED + error));
            return;
        }
        unified(sender, () -> {
            for (String raw : AquaCoreAPI.INSTANCE.showBotData(id, page)) {
                Document row = Document.parse(raw);
                sender.sendMessage(ChatColor.GRAY + row.getString("uuid") + " " + row.get("names") + " " + row.get("reasons"));
            }
        });
    }
    @Command(names = {"botstats apply"}, permission = "op")
    public static void apply(CommandSender sender, @Param(name = "audit-id") String id) {
        if (legacy(id)) {
            sender.sendMessage(ChatColor.YELLOW + "按旧批次的原范围清理；新增范围需要重新 audit。");
            MicetPvP.getInstance().getMatchWinService().applyHistoricalBotAudit(id, report -> complete(sender, report), error -> sender.sendMessage(ChatColor.RED + error));
            return;
        }
        sender.sendMessage(ChatColor.YELLOW + "正在执行联合清理；失败可用同一批次继续。");
        unified(sender, () -> complete(sender, Document.parse(AquaCoreAPI.INSTANCE.applyBotData(id))));
    }
    private static void complete(CommandSender sender, Document report) {
        sender.sendMessage(ChatColor.GREEN + "联合清理完成：删除账号 " + report.get("cleaned") + "，变化或在线跳过 " + report.get("changed"));
    }
}
