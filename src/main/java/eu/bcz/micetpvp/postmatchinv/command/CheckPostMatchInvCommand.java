package eu.bcz.micetpvp.postmatchinv.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.history.MatchHistoryService;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.entity.Player;
import java.util.UUID;

public final class CheckPostMatchInvCommand {
    @Command(names = { "checkPostMatchInv", "_" }, permission = "")
    public static void checkPostMatchInv(Player sender, @Param(name = "target") UUID target,
                                        @Param(name = "match", defaultValue = "latest") String matchId) {
        MatchHistoryService history = MicetPvP.getInstance().getMatchHistoryService();
        if ("latest".equalsIgnoreCase(matchId)) {
            history.openLatest(sender, target);
            return;
        }
        try {
            history.openRecord(sender, UUID.fromString(matchId), target);
        } catch (IllegalArgumentException error) {
            MatchHistoryService.unavailable(sender);
        }
    }

    @Command(names = { "matchhistory", "mh" }, permission = "")
    public static void matchHistory(Player sender) {
        MicetPvP.getInstance().getMatchHistoryService().openHistory(sender);
    }
}