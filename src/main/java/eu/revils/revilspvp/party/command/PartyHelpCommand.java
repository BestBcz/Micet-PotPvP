package eu.revils.revilspvp.party.command;

import com.google.common.collect.ImmutableList;

import eu.revils.revilspvp.RevilsPvPLang;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;

public final class PartyHelpCommand {

    private static final List<String> HELP_MESSAGE = ImmutableList.of(
            ChatColor.translateAlternateColorCodes('&', "&3&m---&8&m------------------------------------------&3&m---"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party create &7- 创建一个组队"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party invite <player> &7- 邀请玩家进入队伍"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party join &7- 加入组队"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party kick <player> &7- 移除一名在你组队里的玩家"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party leave &7- 离开组队"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party disband &7- 解散组队"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party info &7- 查看你的队伍信息"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party chat &7- 组队聊天"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party promote &7- 转让组队"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party settings &7- 打开组队菜单"),
            ChatColor.translateAlternateColorCodes('&', " &b/Party fight &7- 战斗"),
            ChatColor.translateAlternateColorCodes('&',
                    "&3&m---&8&m------------------------------------------&3&m---"));

    @Command(names = { "party", "p", "t", "team", "f", "party help", "p help", "t help", "team help",
            "f help" }, permission = "")
    public static void party(Player sender) {
        HELP_MESSAGE.forEach(sender::sendMessage);
    }

}