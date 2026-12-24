package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.pvpclasses.PvPClassHandler;
import eu.bcz.micetpvp.queue.QueueHandler;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PStatusCommand {

    @Command(names = { "pstatus" }, permission = "op")
    public static void pStatus(Player sender, @Param(name = "target", defaultValue = "self") Player target) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        EventManager eventManager = MicetPvP.getInstance().getEventManager();

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.header").replace("<player>",
                target.getName()));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.in-match")
                .replace("<value>", String.valueOf(matchHandler.isPlayingMatch(target))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.in-match-nc")
                .replace("<value>", String.valueOf(noCacheIsPlayingMatch(target))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.spectating")
                .replace("<value>", String.valueOf(matchHandler.isSpectatingMatch(target))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.spectating-nc")
                .replace("<value>", String.valueOf(noCacheIsSpectatingMatch(target))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.any-match")
                .replace("<value>", String.valueOf(matchHandler.isPlayingOrSpectatingMatch(target))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.any-match-nc")
                .replace("<value>", String.valueOf(noCacheIsPlayingOrSpectatingMatch(target))));
        sender.sendMessage(" ");
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.in-lobby")
                .replace("<value>", String.valueOf(lobbyHandler.isInLobby(target))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.in-queue")
                .replace("<value>", String.valueOf(queueHandler.isQueued(target.getUniqueId()))));
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.in-party")
                .replace("<value>", String.valueOf(partyHandler.hasParty(target))));
        boolean inTournament = eventManager != null && (eventManager.isInTournament(target.getUniqueId())
                || eventManager.isInTournament(partyHandler.getParty(target.getUniqueId())));
        boolean inEvent = eventManager != null && eventManager.isInEventArena(target);
        sender.sendMessage(
                "  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.in-tournament").replace("<value>",
                        String.valueOf(inTournament)));
        sender.sendMessage("  " + ChatColor.GRAY + "In event: " + ChatColor.WHITE + inEvent);
        sender.sendMessage("  " + MicetPvP.getInstance().getMessageConfig().get("admin.pstatus.following")
                .replace("<value>", String.valueOf(followHandler.getFollowing(target).isPresent())));
    }

    private static boolean noCacheIsPlayingMatch(Player target) {
        for (Match match : MicetPvP.getInstance().getMatchHandler().getHostedMatches()) {
            for (MatchTeam team : match.getTeams()) {
                if (team.isAlive(target.getUniqueId())) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean noCacheIsSpectatingMatch(Player target) {
        for (Match match : MicetPvP.getInstance().getMatchHandler().getHostedMatches()) {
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