package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.bcz.micetpvp.lobby.menu.StatisticsMenu;
import eu.bcz.micetpvp.lobby.menu.statistics.KitButton;
import eu.bcz.micetpvp.morpheus.menu.EventsMenu;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class StatsCommand {
    @Command(names = { "stats", "statistics" }, permission = "")
    public static void onCommandExecute(Player sender) {
        EloHandler eloHandler = MicetPvP.getInstance().getEloHandler();
        sender.sendMessage(ChatColor.GRAY + MicetPvPLang.LONG_LINE);
        sender.sendMessage(
                MicetPvP.getInstance().getMessageConfig().get("stats.header").replace("<player>", sender.getName()));
        for (KitType kitType : KitType.getAllTypes()) {
            if (kitType.isSupportsRanked()) {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("stats.elo-entry")
                        .replace("<kit>", kitType.getDisplayName())
                        .replace("<elo>", String.valueOf(eloHandler.getElo(sender, kitType))));
            }
        }
        sender.sendMessage(ChatColor.GRAY + MicetPvPLang.LONG_LINE);
    }

}
