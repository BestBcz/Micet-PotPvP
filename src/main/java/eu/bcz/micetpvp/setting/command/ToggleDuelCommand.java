package eu.bcz.micetpvp.setting.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

/**
 * /toggleduels command, allows players to toggle {@link Setting#RECEIVE_DUELS}
 * setting
 */
public final class ToggleDuelCommand {

    @Command(names = { "toggleduels", "td", "tduels" }, permission = "")
    public static void toggleDuel(Player sender) {
        if (!Setting.RECEIVE_DUELS.canUpdate(sender)) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("setting.no-permission"));
            return;
        }

        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        boolean enabled = !settingHandler.getSetting(sender, Setting.RECEIVE_DUELS);

        settingHandler.updateSetting(sender, Setting.RECEIVE_DUELS, enabled);

        if (enabled) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("setting.toggle-duels.enabled"));
        } else {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("setting.toggle-duels.disabled"));
        }
    }

}