package eu.bcz.micetpvp.queue.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.listener.RankedMatchQualificationListener;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class QueueJoinClickCommand {

    @Command(names = { "_queuejoin" }, permission = "")
    public static void execute(Player player, @Param(name = "kitTypeId") String kitTypeId,
                               @Param(name = "queueType") String queueType) {
        KitType kitType = KitType.byId(kitTypeId);

        if (kitType == null) {
            player.sendMessage(ChatColor.RED + "That queue is no longer available.");
            return;
        }

        boolean ranked;

        if (queueType.equalsIgnoreCase("ranked")) {
            ranked = true;
        } else if (queueType.equalsIgnoreCase("unranked")) {
            ranked = false;
        } else {
            player.sendMessage(ChatColor.RED + "That queue is no longer available.");
            return;
        }

        if (ranked) {
            if (!kitType.isSupportsRanked()) {
                player.sendMessage(ChatColor.RED + "This queue no longer supports ranked matches.");
                return;
            }

            if (!RankedMatchQualificationListener.isQualified(player.getUniqueId())) {
                int needed = RankedMatchQualificationListener.getWinsNeededToQualify(player.getUniqueId());
                player.sendMessage(ChatColor.RED + "You can't join ranked queues with less than "
                        + RankedMatchQualificationListener.MIN_MATCH_WINS + " unranked 1v1 wins. You need "
                        + needed + " more wins!");
                return;
            }
        }

        eu.bcz.micetpvp.nomisplace.NoMisplaceKb.chooseQueue(player, kitType, ranked, false,
                kb -> MicetPvP.getInstance().getQueueHandler().joinQueue(player, kitType, ranked, kb));
    }
}
