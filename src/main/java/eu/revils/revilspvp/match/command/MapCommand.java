package eu.revils.revilspvp.match.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.arena.Arena;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class MapCommand {

    @Command(names = { "map" }, permission = "")
    public static void map(Player sender) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(sender);

        if (match == null) {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("match.map.not-in-match"));
            return;
        }

        Arena arena = match.getArena();
        sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("match.map.format")
                .replace("<copy>", String.valueOf(arena.getCopy()))
                .replace("<map>", arena.getSchematic()));
    }

}