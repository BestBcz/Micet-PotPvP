package eu.revils.revilspvp.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.duel.DuelHandler;
import eu.revils.revilspvp.follow.FollowHandler;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.revils.revilspvp.lobby.LobbyHandler;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchHandler;
import eu.revils.revilspvp.match.MatchTeam;
import eu.revils.revilspvp.party.PartyHandler;
import eu.revils.revilspvp.pvpclasses.PvPClassHandler;
import eu.revils.revilspvp.queue.QueueHandler;
import eu.revils.revilspvp.tournament.TournamentHandler;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PStatusCommand {

    @Command(names = { "pstatus" }, permission = "op")
    public static void pStatus(Player sender, @Param(name = "target", defaultValue = "self") Player target) {
        MatchHandler matchHandler = RevilsPvP.getInstance().getMatchHandler();
        QueueHandler queueHandler = RevilsPvP.getInstance().getQueueHandler();
        PartyHandler partyHandler = RevilsPvP.getInstance().getPartyHandler();
        LobbyHandler lobbyHandler = RevilsPvP.getInstance().getLobbyHandler();
        FollowHandler followHandler = RevilsPvP.getInstance().getFollowHandler();
        TournamentHandler tournamentHandler = RevilsPvP.getInstance().getTournamentHandler();

        sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.header").replace("<player>",
                target.getName()));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.in-match")
                .replace("<value>", String.valueOf(matchHandler.isPlayingMatch(target))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.in-match-nc")
                .replace("<value>", String.valueOf(noCacheIsPlayingMatch(target))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.spectating")
                .replace("<value>", String.valueOf(matchHandler.isSpectatingMatch(target))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.spectating-nc")
                .replace("<value>", String.valueOf(noCacheIsSpectatingMatch(target))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.any-match")
                .replace("<value>", String.valueOf(matchHandler.isPlayingOrSpectatingMatch(target))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.any-match-nc")
                .replace("<value>", String.valueOf(noCacheIsPlayingOrSpectatingMatch(target))));
        sender.sendMessage(" ");
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.in-lobby")
                .replace("<value>", String.valueOf(lobbyHandler.isInLobby(target))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.in-queue")
                .replace("<value>", String.valueOf(queueHandler.isQueued(target.getUniqueId()))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.in-party")
                .replace("<value>", String.valueOf(partyHandler.hasParty(target))));
        sender.sendMessage(
                "  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.in-tournament").replace("<value>",
                        String.valueOf(tournamentHandler.isInTournament(partyHandler.getParty(target.getUniqueId())))));
        sender.sendMessage("  " + RevilsPvP.getInstance().getMessageConfig().get("admin.pstatus.following")
                .replace("<value>", String.valueOf(followHandler.getFollowing(target).isPresent())));
    }

    private static boolean noCacheIsPlayingMatch(Player target) {
        for (Match match : RevilsPvP.getInstance().getMatchHandler().getHostedMatches()) {
            for (MatchTeam team : match.getTeams()) {
                if (team.isAlive(target.getUniqueId())) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean noCacheIsSpectatingMatch(Player target) {
        for (Match match : RevilsPvP.getInstance().getMatchHandler().getHostedMatches()) {
            if (match.isSpectator(target.getUniqueId())) {
                return true;
            }
        }

        return false;
    }

    private static boolean noCacheIsPlayingOrSpectatingMatch(Player target) {
        return noCacheIsPlayingMatch(target) || noCacheIsSpectatingMatch(target);
    }

}