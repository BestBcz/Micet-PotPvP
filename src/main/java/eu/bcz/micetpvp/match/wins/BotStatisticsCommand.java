package eu.bcz.micetpvp.match.wins;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public final class BotStatisticsCommand {
    private static MatchWinService ready(CommandSender sender) {
        MatchWinService wins = MicetPvP.getInstance().getMatchWinService();
        if (wins == null || !wins.isReady()) sender.sendMessage(ChatColor.RED + "请等待胜场初始化完成。");
        return wins != null && wins.isReady() ? wins : null;
    }

    @Command(names = {"botstats audit"}, permission = "op", description = "Preview historical bot statistics cleanup")
    public static void audit(CommandSender sender) {
        MatchWinService wins = ready(sender);
        if (wins == null) return;
        sender.sendMessage(ChatColor.YELLOW + "正在从统计和旧比赛档案生成一次性候选名单，不删除数据。");
        wins.auditHistoricalBots(report -> {
            sender.sendMessage(ChatColor.YELLOW + "候选 " + report.get("count") + "，名称存在冲突而跳过 " + report.get("conflictingNames") + "。");
            sender.sendMessage(ChatColor.GRAY + "完整名单：" + report.getString("report"));
            sender.sendMessage(ChatColor.YELLOW + "查看：/botstats show " + report.getString("id") + " 1");
            sender.sendMessage(ChatColor.YELLOW + "确认整批为 bot 后执行：/botstats apply " + report.getString("id"));
        }, error -> sender.sendMessage(ChatColor.RED + "审计未完成，详情见服务器日志。"));
    }

    @Command(names = {"botstats show"}, permission = "op", description = "Show a page of historical cleanup candidates")
    public static void show(CommandSender sender, @Param(name = "audit-id") String id,
                            @Param(name = "page", defaultValue = "1") int page) {
        MatchWinService wins = ready(sender);
        if (wins == null) return;
        if (page < 1 || page > Integer.MAX_VALUE / 20) { sender.sendMessage(ChatColor.RED + "页码必须为正数。"); return; }
        wins.showHistoricalBotAudit(id, page, entries -> {
            sender.sendMessage(ChatColor.YELLOW + "候选名单，第 " + page + " 页：");
            for (org.bson.Document entry : entries) sender.sendMessage(ChatColor.GRAY + entry.getString("uuid")
                    + " " + entry.get("names") + " " + entry.getString("status"));
            if (entries.isEmpty()) sender.sendMessage(ChatColor.GRAY + "本页没有候选；完整名单见审计生成的 CSV。");
        }, error -> sender.sendMessage(ChatColor.RED + "无法查看该审计，详情见服务器日志。"));
    }

    @Command(names = {"botstats apply"}, permission = "op", description = "Back up and delete an approved historical bot batch")
    public static void apply(CommandSender sender, @Param(name = "audit-id") String id) {
        MatchWinService wins = ready(sender);
        if (wins == null) return;
        sender.sendMessage(ChatColor.YELLOW + "正在备份并清理该批次；不会保存旧 bot 身份名单。");
        wins.applyHistoricalBotAudit(id, report -> sender.sendMessage(ChatColor.GREEN + "清理完成：删除账号 "
                        + report.get("cleaned") + "，资料变化或在线而跳过 " + report.get("changed") + "。"),
                error -> sender.sendMessage(ChatColor.RED + "清理未完成，备份和进度保留；可再次 apply 同一批次，详情见日志。"));
    }

    @Command(names = {"botstats cleanup"}, permission = "op", description = "Clean statistics for confirmed bot identities")
    public static void cleanup(CommandSender sender) {
        MatchWinService wins = ready(sender);
        if (wins == null) return;
        sender.sendMessage(ChatColor.YELLOW + "正在检查已登记 bot；清理前会备份原统计文档。");
        wins.cleanupBots(report -> sender.sendMessage(ChatColor.GREEN + "清理完成：确认 bot " + report.botPlayers
                        + "，删除 matches " + report.removedMatches + "，playerStatistics " + report.removedStatistics
                        + "。已清除对应排位资格。"),
                error -> sender.sendMessage(ChatColor.RED + "清理未完成，可重试；原文档备份保留。详情见服务器日志。"));
    }
}
