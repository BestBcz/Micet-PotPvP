package eu.revils.revilspvp.match.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class LeaveCommand {

    @Command(names = { "spawn", "leave" }, permission = "")
    public static void leave(Player sender) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();

        if (matchHandler.isPlayingMatch(sender)) {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("match.leave.playing-error"));
            return;
        }

        sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("match.leave.teleporting"));

        Match spectating = matchHandler.getMatchSpectating(sender);

        if (spectating == null) {
            RevilsPvP.getInstance().getLobbyHandler().returnToLobby(sender);
        } else {
            spectating.removeSpectator(sender);
        }
    }

}