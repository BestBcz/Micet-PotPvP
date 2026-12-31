package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.entity.Player;

import java.util.regex.Pattern;

public final class HelpCommand {
    // Existing servers keep their own messages.yml. Only refresh the Micet version label.
    private static final Pattern FOOTER_VERSION = Pattern.compile("(?i)(Micet(?:[ -]|§[0-9a-fk-or])+)REv\\d+(?=\\s*$)");

    @Command(names = { "help", "?", "halp", "helpme" }, permission = "")
    public static void help(Player sender) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        MicetPvP.getInstance().getMessageConfig().getList("help.header").forEach(sender::sendMessage);

        if (matchHandler.isPlayingOrSpectatingMatch(sender)) {
            MicetPvP.getInstance().getMessageConfig().getList("help.match").forEach(sender::sendMessage);
        } else {
            MicetPvP.getInstance().getMessageConfig().getList("help.lobby").forEach(sender::sendMessage);
        }

        MicetPvP.getInstance().getMessageConfig().getList("help.footer").forEach(line ->
                sender.sendMessage(FOOTER_VERSION.matcher(line).replaceFirst("$1" + MicetPvPLang.REVISION)));
    }

}
