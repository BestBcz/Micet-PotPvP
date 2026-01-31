package eu.revils.revilspvp.party.command;

import com.google.common.collect.ImmutableList;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.RevilsPvPLang;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;

public final class PartyHelpCommand {

    @Command(names = { "party", "p", "t", "team", "f", "party help", "p help", "t help", "team help",
            "f help" }, permission = "")
    public static void party(Player sender) {
        List<String> helpMessage = RevilsPvP.getInstance().getMessageConfig().getList("party.help");
        if (helpMessage != null) {
            helpMessage.forEach(sender::sendMessage);
        } else {
            sender.sendMessage(ChatColor.RED + "Party help message not found.");
        }
    }

}