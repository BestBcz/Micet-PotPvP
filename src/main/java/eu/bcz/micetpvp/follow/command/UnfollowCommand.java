package eu.bcz.micetpvp.follow.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class UnfollowCommand {

    @Command(names = { "unfollow" }, permission = "")
    public static void unfollow(Player sender) {
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (!followHandler.getFollowing(sender).isPresent()) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("follow.not-following"));
            return;
        }

        Match spectating = matchHandler.getMatchSpectating(sender);

        if (spectating != null) {
            spectating.removeSpectator(sender);
        }

        followHandler.stopFollowing(sender);
    }

}