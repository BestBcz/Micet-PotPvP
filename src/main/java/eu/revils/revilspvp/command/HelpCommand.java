package eu.revils.revilspvp.command;

import com.google.common.collect.ImmutableList;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.match.MatchHandler;
import org.bukkit.entity.Player;

import java.util.List;

public final class HelpCommand {

    @Command(names = { "help", "?", "halp", "helpme" }, permission = "")
    public static void help(Player sender) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();

        RevilsPvP.getInstance().getMessageConfig().getList("help.header").forEach(sender::sendMessage);

        if (matchHandler.isPlayingOrSpectatingMatch(sender)) {
            RevilsPvP.getInstance().getMessageConfig().getList("help.match").forEach(sender::sendMessage);
        } else {
            RevilsPvP.getInstance().getMessageConfig().getList("help.lobby").forEach(sender::sendMessage);
        }

        RevilsPvP.getInstance().getMessageConfig().getList("help.footer").forEach(sender::sendMessage);
    }

}
