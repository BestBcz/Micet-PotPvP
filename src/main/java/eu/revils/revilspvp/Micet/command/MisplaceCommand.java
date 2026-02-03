package eu.revils.revilspvp.Micet.command;

import eu.revils.revilspvp.Micet.handler.MisplaceHandler;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public class MisplaceCommand {

    @Command(names = { "misplace" }, permission = "arenareset.admin")
    public static void misplace(Player sender, @Param(name = "target/on/off", defaultValue = "help") String arg) {
        MisplaceHandler handler = RevilsPvP.getInstance().getMisplaceHandler();

        if (arg.equalsIgnoreCase("help")) {
            sender.sendMessage(ChatColor.YELLOW + "=== Misplace 控制台 ===");
            sender.sendMessage(ChatColor.GOLD + "/misplace on " + ChatColor.WHITE + "- 全局开启");
            sender.sendMessage(ChatColor.GOLD + "/misplace off " + ChatColor.WHITE + "- 全局关闭");
            sender.sendMessage(ChatColor.GOLD + "/misplace <玩家名> " + ChatColor.WHITE + "- 查看玩家当前Misplace值");
            sender.sendMessage(
                    ChatColor.GRAY + "当前全局状态: " + (handler.isEnabled ? ChatColor.GREEN + "开启" : ChatColor.RED + "关闭"));
            return;
        }

        if (arg.equalsIgnoreCase("off")) {
            handler.isEnabled = false;
            sender.sendMessage(ChatColor.YELLOW + "[Misplace] 功能已全局关闭。");
            return;
        }

        if (arg.equalsIgnoreCase("on")) {
            handler.isEnabled = true;
            sender.sendMessage(ChatColor.GREEN + "[Misplace] 已全局开启！");
            sender.sendMessage(ChatColor.GRAY + "说明: 延迟数值根据玩家所在的 Kit 自动调整。");
            return;
        }

        // 尝试作为玩家名进行查询
        Player target = RevilsPvP.getInstance().getServer().getPlayer(arg);
        if (target != null) {
            double delay = handler.getPlayerDelay(target);

            sender.sendMessage(ChatColor.GREEN + "查询结果: " + ChatColor.WHITE + target.getName());
            if (delay > 0) {
                sender.sendMessage(ChatColor.GREEN + "当前 Misplace 设置: " + ChatColor.YELLOW
                        + String.format("%.1f", delay) + " ticks");
                sender.sendMessage(ChatColor.GRAY + "(注意: 此数值仅在连击/Combo状态下生效)");
            } else {
                sender.sendMessage(ChatColor.RED + "当前 Misplace 设置: 0.0 (未开启/无Kit/排位模式)");
            }
            return;
        }

        sender.sendMessage(ChatColor.RED + "未知指令或玩家不在线。用法: /misplace [on/off/玩家ID]");
    }
}
