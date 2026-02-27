package eu.bcz.micetpvp.match.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class LeaveCommand {

    @Command(names = { "spawn", "leave" }, permission = "")
    public static void leave(Player sender) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (matchHandler.isPlayingMatch(sender)) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.leave.playing-error"));
            return;
        }

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.leave.teleporting"));

        Match spectating = matchHandler.getMatchSpectating(sender);

        if (spectating == null) {
            MicetPvP.getInstance().getLobbyHandler().returnToLobby(sender);
        } else {
            spectating.removeSpectator(sender);
        }
    }

}