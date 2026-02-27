package eu.bcz.micetpvp.follow.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.command.LeaveCommand;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;

public class SilentFollowCommand {

    @Command(names = "silentfollow", permission = "revilspvp.silent")
    public static void silentfollow(Player sender, @Param(name = "target") Player target) {
        sender.setMetadata("ModMode", new FixedMetadataValue(MicetPvP.getInstance(), true));
        sender.setMetadata("invisible", new FixedMetadataValue(MicetPvP.getInstance(), true));

        if (MicetPvP.getInstance().getPartyHandler().hasParty(sender)) {
            LeaveCommand.leave(sender);
        }

        FollowCommand.follow(sender, target);
    }

}
