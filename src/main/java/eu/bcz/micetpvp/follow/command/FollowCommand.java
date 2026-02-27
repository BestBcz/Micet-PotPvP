package eu.bcz.micetpvp.follow.command;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class FollowCommand {

    @Command(names = { "follow" }, permission = "")
    public static void follow(Player sender, @Param(name = "target") Player target) {
        if (!MicetPvPValidation.canFollowSomeone(sender)) {
            return;
        }

        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("follow.self-error"));
            return;
        } else if (!settingHandler.getSetting(target, Setting.ALLOW_SPECTATORS)) {
            if (sender.isOp()) {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("follow.bypass-message")
                        .replace("<player>", target.getName()));
            } else {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("follow.no-spectators")
                        .replace("<player>", target.getName()));
                return;
            }
        }

        Game game = GameQueue.INSTANCE.getCurrentGame(target);
        if (game != null && game.getPlayers().contains(target)) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("follow.target-playing")
                    .replace("<player>", target.getName()));
            return;
        }

        followHandler.getFollowing(sender).ifPresent(fo -> UnfollowCommand.unfollow(sender));

        if (matchHandler.isSpectatingMatch(sender)) {
            matchHandler.getMatchSpectating(sender).removeSpectator(sender);
        }

        followHandler.startFollowing(sender, target);
    }

}