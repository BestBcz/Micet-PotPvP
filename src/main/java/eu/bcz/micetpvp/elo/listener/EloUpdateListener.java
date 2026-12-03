package eu.bcz.micetpvp.elo.listener;

import com.google.common.base.Joiner;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import eu.bcz.micetpvp.elo.EloCalculator;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class EloUpdateListener implements Listener {

    private static final String ELO_CHANGE_MESSAGE = ChatColor.translateAlternateColorCodes('&', "&bElo Changes: &a%s +%d (%d) &c%s -%d (%d)");

    private final EloHandler eloHandler;
    private final EloCalculator eloCalculator;

    public EloUpdateListener(EloHandler eloHandler, EloCalculator eloCalculator) {
        this.eloHandler = eloHandler;
        this.eloCalculator = eloCalculator;
    }

    // Settle and persist Elo at NORMAL so history snapshots (HIGHEST)
    // and immediate notifications (MONITOR) both observe the updated result.
    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        Match match = event.getMatch();
        KitType kitType = match.getKitType();
        List<MatchTeam> teams = match.getTeams();

        if (eu.bcz.micetpvp.match.wins.MatchResultSnapshot.capture(match).hasBots(
                eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy::isBot)
                || !match.isRanked() || teams.size() != 2 || match.getWinner() == null) {
            return;
        }

        MatchTeam winnerTeam = match.getWinner();
        MatchTeam loserTeam = teams.get(0) == winnerTeam ? teams.get(1) : teams.get(0);

        EloCalculator.Result result = eloCalculator.calculate(
            eloHandler.getElo(winnerTeam.getAllMembers(), kitType),
            eloHandler.getElo(loserTeam.getAllMembers(), kitType)
        );

        eloHandler.setElo(winnerTeam.getAllMembers(), kitType, result.getWinnerNew());
        eloHandler.setElo(loserTeam.getAllMembers(), kitType, result.getLoserNew());

        match.setEloChange(result);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMatchEndNotify(MatchEndEvent event) {
        Match match = event.getMatch();
        EloCalculator.Result result = match.getEloChange();

        if (result == null) {
            return;
        }

        List<MatchTeam> teams = match.getTeams();
        MatchTeam winnerTeam = match.getWinner();
        if (teams.size() != 2 || winnerTeam == null) {
            return;
        }
        MatchTeam loserTeam = teams.get(0) == winnerTeam ? teams.get(1) : teams.get(0);

        String winnerStr;
        String loserStr;

        if (winnerTeam.getAllMembers().size() == 1 && loserTeam.getAllMembers().size() == 1) {
            winnerStr = MicetPvP.getInstance().getUuidCache().name(winnerTeam.getFirstMember());
            loserStr = MicetPvP.getInstance().getUuidCache().name(loserTeam.getFirstMember());
        } else {
            winnerStr = Joiner.on(", ").join(PatchedPlayerUtils.mapToNames(winnerTeam.getAllMembers()));
            loserStr = Joiner.on(", ").join(PatchedPlayerUtils.mapToNames(loserTeam.getAllMembers()));
        }

        // we negate loser gain to convert negative gain to positive (which we prefix with - in the string)
        String message = String.format(
            ELO_CHANGE_MESSAGE,
            winnerStr,
            result.getWinnerGain(),
            result.getWinnerNew(),
            loserStr,
            -result.getLoserGain(),
            result.getLoserNew()
        );
        sendEloChangeMessage(match, message);
    }

    private void sendEloChangeMessage(Match match, String message) {
        Set<UUID> recipients = new LinkedHashSet<>();
        for (MatchTeam team : match.getTeams()) {
            recipients.addAll(team.getAllMembers());
        }
        Set<UUID> spectators = match.getSpectators();
        if (spectators != null) {
            recipients.addAll(spectators);
        }

        for (UUID recipientUuid : recipients) {
            Player player = Bukkit.getPlayer(recipientUuid);
            if (player != null && player.isOnline()) {
                player.sendMessage(message);
            }
        }
    }

}