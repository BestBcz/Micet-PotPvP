package eu.bcz.micetpvp.queue.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.listener.RankedMatchQualificationListener;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class QueueJoinClickCommand {

    @Command(names = { "_queuejoin" }, permission = "")
    public static void execute(Player player, @Param(name = "kitTypeId") String kitTypeId,
                               @Param(name = "queueType") String queueType,
                               @Param(name = "selection", defaultValue = "none") String selection) {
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

        if (NoMisplaceKb.isKit(kitType) && !"none".equalsIgnoreCase(selection)) {
            KbSelection kbSelection;
            try {
                kbSelection = KbSelection.preset(selection);
            } catch (IllegalArgumentException exception) {
                player.sendMessage(ChatColor.RED + "That queue's KB profile is no longer available.");
                return;
            }
            MicetPvP.getInstance().getQueueHandler().joinQueue(player, kitType, ranked, kbSelection);
            return;
        }

        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(kitType) && !"none".equalsIgnoreCase(selection)) {
            eu.bcz.micetpvp.builduhc.BuildUhcMode mode;
            try {
                mode = eu.bcz.micetpvp.builduhc.BuildUhcMode.parse(selection);
            } catch (IllegalArgumentException exception) {
                player.sendMessage(ChatColor.RED + exception.getMessage());
                return;
            }
            MicetPvP.getInstance().getQueueHandler().joinQueue(player, kitType, ranked, null, mode);
            return;
        }

        eu.bcz.micetpvp.match.MatchOptionFlow.chooseQueue(player, kitType, ranked, false,
                (kb, mode) -> MicetPvP.getInstance().getQueueHandler().joinQueue(player, kitType, ranked, kb, mode));
    }
}
