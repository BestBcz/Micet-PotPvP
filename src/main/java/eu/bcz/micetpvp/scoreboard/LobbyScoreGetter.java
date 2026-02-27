package eu.bcz.micetpvp.scoreboard;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import net.frozenorb.qlib.util.TimeUtils;
import eu.bcz.micetpvp.tournament.Tournament;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.queue.MatchQueue;
import eu.bcz.micetpvp.queue.MatchQueueEntry;
import eu.bcz.micetpvp.queue.QueueHandler;
import net.frozenorb.qlib.util.LinkedList;

final class LobbyScoreGetter implements BiConsumer<Player, LinkedList<String>> {

    @Override
    public void accept(Player player, LinkedList<String> scores) {
        MatchQueueEntry entry = getQueueEntry(player);
        boolean isRanked = entry != null && entry.getQueue().isRanked();

        // Queue Layout
        if (entry != null) {
            ScoreboardHelper.addSeparator(scores);
            scores.add("&fSearching for match...");

            if (isRanked) {
                EloHandler eloHandler = MicetPvP.getInstance().getEloHandler();
                MatchQueue queue = entry.getQueue();
                int elo = eloHandler.getElo(entry.getMembers(), queue.getKitType());
                int window = entry.getWaitSeconds() * QueueHandler.RANKED_WINDOW_GROWTH_PER_SECOND;
                scores.add("&fElo range&7: &b" + Math.max(0, elo - window) + "&7-&b" + (elo + window));
            }

            scores.add("&fDuration&7: &b" + TimeUtils.formatIntoMMSS(entry.getWaitSeconds()));
            scores.add("&fQueuing&7: &b" + entry.getQueue().getKitType().getDisplayName());
            scores.add("");
            scores.add(ScoreboardHelper.FOOTER);

            if (!isParty(player)) {
                ScoreboardHelper.addSeparatorLong(scores);
            }
            // Lobby Layout
        } else {
            ScoreboardHelper.addSeparator(scores);
            scores.add("&fOnline&7: &b" + MicetPvP.getInstance().getCache().getOnlineCount());
            scores.add("&fPing&7: &b" + net.frozenorb.qlib.util.PlayerUtils.getPing(player));
            scores.add("");
            scores.add("&fIn Queue&7: &b" + MicetPvP.getInstance().getQueueHandler().getQueuedCount());
            scores.add("&fIn Fights&7: &b" + MicetPvP.getInstance().getCache().getFightsCount());
            scores.add("");

            if (!isParty(player)) {
                scores.add(ScoreboardHelper.FOOTER);
                ScoreboardHelper.addSeparatorLong(scores);
            }
        }

        // Party Addition
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);
        if (party != null) {
            scores.add("&fParty Owner&7: &b" + MicetPvP.getInstance().getUuidCache().name(party.getLeader()));
            scores.add("&fParty Members&7: &b" + party.getMembers().size());
            scores.add("");
            scores.add(ScoreboardHelper.FOOTER);
            ScoreboardHelper.addSeparatorLong(scores);
        }

        // Tournament (Keep original logic appended if exists, or remove if not needed
        // per request. Keeping it out for now to match strict YAML req)
        Tournament tournament = MicetPvP.getInstance().getTournamentHandler().getTournament();
        if (tournament != null) {
            // Tournament logic if needed
        }
    }

    private boolean isParty(Player player) {
        return MicetPvP.getInstance().getPartyHandler().getParty(player) != null;
    }

    private MatchQueueEntry getQueueEntry(Player player) {
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();

        Party playerParty = partyHandler.getParty(player);
        if (playerParty != null) {
            return queueHandler.getQueueEntry(playerParty);
        } else {
            return queueHandler.getQueueEntry(player.getUniqueId());
        }
    }

}