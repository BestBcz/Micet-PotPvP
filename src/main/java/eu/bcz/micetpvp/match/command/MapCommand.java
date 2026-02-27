package eu.bcz.micetpvp.match.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class MapCommand {

    @Command(names = { "map" }, permission = "")
    public static void map(Player sender) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(sender);

        if (match == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.map.not-in-match"));
            return;
        }

        Arena arena = match.getArena();
        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.map.format")
                .replace("<copy>", String.valueOf(arena.getCopy()))
                .replace("<map>", arena.getSchematic()));
    }

}