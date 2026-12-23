package eu.bcz.micetpvp.scoreboard;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.BiConsumer;

import net.frozenorb.qlib.util.LinkedList;
import net.frozenorb.qlib.util.PlayerUtils;
import net.frozenorb.qlib.util.TimeUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import com.google.common.collect.ImmutableMap;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.BoxingRules;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.Party;

final class MatchScoreGetter implements BiConsumer<Player, LinkedList<String>> {

    MatchScoreGetter() {
    }

    @Override
    public void accept(Player player, LinkedList<String> scores) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(player);

        if (match == null)
            return;

        if (match.getBedFightData() != null) {
            renderBedFight(scores, match, player);
            return;
        }
        if (match.getFireballFightData() != null) {
            renderFireballFight(scores, match, player);
            return;
        }
        if (match.getBlockFightData() != null) {
            renderBlockFight(scores, match, player);
            return;
        }
        if (match.getEmeraldRushData() != null) {
            renderEmeraldRush(scores, match, player);
            return;
        }

        boolean isParticipant = match.getTeam(player.getUniqueId()) != null;

        if (isParticipant) {
            renderParticipant(scores, match, player);
        } else {
            renderSpectator(scores, match);
        }
    }

    private void renderParticipant(LinkedList<String> scores, Match match, Player player) {
        List<MatchTeam> teams = match.getTeams();

        // Determine Match Type
        boolean isPartyFFA = match.getContext().isPartyFfa();
        boolean isDuel = !isPartyFFA && teams.size() == 2 && teams.get(0).getAllMembers().size() == 1
                && teams.get(1).getAllMembers().size() == 1;

        boolean isPartySplit = false;

        if (!isDuel && !isPartyFFA && teams.size() == 2) {
            Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);
            if (party != null) {
                // Check if all members in match are in this party
                boolean allInParty = true;
                for (MatchTeam team : teams) {
                    for (UUID member : team.getAllMembers()) {
                        if (!party.isMember(member) && !party.isLeader(member)) {
                            allInParty = false;
                            break;
                        }
                    }
                }
                if (allInParty)
                    isPartySplit = true;
            }
        }

        if (isDuel) {
            renderDuel(scores, match, player);
        } else if (isPartyFFA) {
            renderPartyFFA(scores, match, player);
        } else if (isPartySplit) {
            renderPartySplit(scores, match, player);
        } else {
            // Default to Party vs Party or generic Team match
            renderPartyVsParty(scores, match, player);
        }
    }

    // --- Layout Implementations ---

    private void renderBedFight(LinkedList<String> scores, Match match, Player player) {
        MatchTeam blueTeam = match.getTeams().get(0);
        MatchTeam redTeam = match.getTeams().get(1);
        MatchTeam viewingTeam = match.getPreviousTeam(player.getUniqueId());
        MatchTeam firstTeam = viewingTeam == null || viewingTeam == blueTeam ? redTeam : blueTeam;
        MatchTeam secondTeam = firstTeam == blueTeam ? redTeam : blueTeam;

        ScoreboardHelper.addSeparator(scores);
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("");
        addBedFightPlayer(scores, match, player, firstTeam);
        addBedFightPlayer(scores, match, player, secondTeam);

        scores.add("");
        scores.add("&fKills&7: &b" + match.getBedFightData().getKills(player.getUniqueId()));
        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private void addBedFightPlayer(LinkedList<String> scores, Match match, Player viewer, MatchTeam team) {
        UUID memberUuid = team.getFirstMember();
        Player member = Bukkit.getPlayer(memberUuid);
        String memberName = member != null ? member.getName() : MicetPvP.getInstance().getUuidCache().name(memberUuid);
        String ping = member != null ? PlayerUtils.getPing(member) + "ms" : "--ms";
        String bedStatus = match.getBedFightData().isBedAlive(team) ? "&b\u2714" : "&c\u2718";
        String you = "";

        if (memberUuid.equals(viewer.getUniqueId())) {
            you = team == match.getTeams().get(0) ? " &9(You)" : " &c(You)";
        }

        scores.add("&b" + memberName + "&7: &f" + ping + " " + bedStatus + you);
    }

    private void renderFireballFight(LinkedList<String> scores, Match match, Player player) {
        MatchTeam blueTeam = match.getTeams().get(0);
        MatchTeam redTeam = match.getTeams().get(1);
        MatchTeam viewingTeam = match.getPreviousTeam(player.getUniqueId());
        MatchTeam firstTeam = viewingTeam == null || viewingTeam == blueTeam ? redTeam : blueTeam;
        MatchTeam secondTeam = firstTeam == blueTeam ? redTeam : blueTeam;

        ScoreboardHelper.addSeparator(scores);
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("");
        addFireballFightTeam(scores, match, player, firstTeam);
        addFireballFightTeam(scores, match, player, secondTeam);

        scores.add("");
        scores.add("&fKills&7: &b" + match.getFireballFightData().getKills(player.getUniqueId()));
        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private void addFireballFightTeam(LinkedList<String> scores, Match match, Player viewer, MatchTeam team) {
        UUID memberUuid = team.getFirstMember();
        Player member = Bukkit.getPlayer(memberUuid);
        String memberName = member != null ? member.getName() : MicetPvP.getInstance().getUuidCache().name(memberUuid);
        String ping = member != null ? PlayerUtils.getPing(member) + "ms" : "--ms";
        String bedStatus = match.getFireballFightData().isBedAlive(team) ? "&b\u2714" : "&c\u2718";
        String you = "";
        if (team.getAllMembers().contains(viewer.getUniqueId())) {
            you = team == match.getTeams().get(0) ? " &9(You)" : " &c(You)";
        }
        scores.add("&b" + memberName + "&7: &f" + ping + " " + bedStatus + you);
    }

    private void renderBlockFight(LinkedList<String> scores, Match match, Player player) {
        eu.bcz.micetpvp.blockfight.BlockFightMatchData data = match.getBlockFightData();
        int limit = data.getHitLimit();
        List<MatchTeam> teams = match.getTeams();
        MatchTeam ourTeam = match.getPreviousTeam(player.getUniqueId());

        ScoreboardHelper.addSeparator(scores);
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("");

        if (teams.size() == 2 && !match.getContext().isPartyFfa() && ourTeam != null) {
            MatchTeam otherTeam = teams.get(0) == ourTeam ? teams.get(1) : teams.get(0);
            int ourHits = data.getTeamHits(ourTeam);
            int theirHits = data.getTeamHits(otherTeam);
            int diff = ourHits - theirHits;
            String diffText = diff > 0 ? "&a(+" + diff + ")" : (diff < 0 ? "&c(" + diff + ")" : "&7(0)");
            int combo = match.getCombos().getOrDefault(player.getUniqueId(), 0);

            scores.add("&fHits&7: " + diffText);
            scores.add("&bYou&7: &f" + ourHits + "/" + limit);
            scores.add("&bThem&7: &f" + theirHits + "/" + limit);
            scores.add("&fCombo&7: &b" + combo);
            scores.add("");

            Player opponent = Bukkit.getPlayer(otherTeam.getFirstMember());
            if (opponent != null) {
                scores.add("&fTheir Ping&7: &b" + PlayerUtils.getPing(opponent) + "ms");
            }
            scores.add("&fYour Ping&7: &b" + PlayerUtils.getPing(player) + "ms");
        } else {
            int ourHits = ourTeam == null ? 0 : data.getTeamHits(ourTeam);
            MatchTeam leader = data.getLeadingTeam();
            int leaderHits = data.getTeamHits(leader);
            String leaderName = leader != null && leader.getFirstMember() != null
                    ? MicetPvP.getInstance().getUuidCache().name(leader.getFirstMember())
                    : "--";
            int combo = match.getCombos().getOrDefault(player.getUniqueId(), 0);

            if (ourTeam != null) {
                scores.add("&bYour Hits&7: &f" + ourHits + "/" + limit);
            }
            scores.add("&fLeader&7: &b" + leaderName + " &7(&f" + leaderHits + "/" + limit + "&7)");
            scores.add("&fCombo&7: &b" + combo);
            scores.add("");
            scores.add("&fPing&7: &b" + PlayerUtils.getPing(player) + "ms");
        }

        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private void renderEmeraldRush(LinkedList<String> scores, Match match, Player player) {
        eu.bcz.micetpvp.emeraldrush.EmeraldRushMatchData data = match.getEmeraldRushData();
        MatchTeam blueTeam = match.getTeams().get(0);
        MatchTeam redTeam = match.getTeams().get(1);
        MatchTeam ourTeam = match.getPreviousTeam(player.getUniqueId());
        MatchTeam otherTeam = ourTeam == blueTeam ? redTeam : blueTeam;

        ScoreboardHelper.addSeparator(scores);
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("");
        scores.add("&a&lLives");

        if (ourTeam != null) {
            scores.add("&bYou&7: " + formatEmeraldLives(data.getLives(ourTeam)));
            scores.add("&bThem&7: " + formatEmeraldLives(data.getLives(otherTeam)));
        } else {
            scores.add("&9Blue&7: " + formatEmeraldLives(data.getLives(blueTeam)));
            scores.add("&cRed&7: " + formatEmeraldLives(data.getLives(redTeam)));
        }

        scores.add("");
        if (ourTeam != null) {
            Player opponent = Bukkit.getPlayer(otherTeam.getFirstMember());
            if (opponent != null) {
                scores.add("&fTheir Ping&7: &b" + PlayerUtils.getPing(opponent) + "ms");
            }
            scores.add("&fYour Ping&7: &b" + PlayerUtils.getPing(player) + "ms");
        } else {
            scores.add("&fKit&7: &b" + match.getKitType().getDisplayName());
        }

        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private static String formatEmeraldLives(int lives) {
        return lives > 0 ? "&f" + lives : "&c\u2718";
    }

    private void renderDuel(LinkedList<String> scores, Match match, Player player) {
        MatchTeam ourTeam = match.getTeam(player.getUniqueId());
        MatchTeam otherTeam = match.getTeams().get(0) == ourTeam ? match.getTeams().get(1) : match.getTeams().get(0);
        Player opponent = Bukkit.getPlayer(otherTeam.getFirstMember());
        String opponentName = opponent != null ? opponent.getName()
                : MicetPvP.getInstance().getUuidCache().name(otherTeam.getFirstMember());

        ScoreboardHelper.addSeparator(scores);
        // Round/BestOf logic excluded as not easily available on Match object

        scores.add("&fOpponent&7: &b" + opponentName);

        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("");

        boolean isBoxing = match.getKitType().getId().toUpperCase().contains("BOXING");
        if (isBoxing) {
            int yourHits = match.getTotalHits().getOrDefault(player.getUniqueId(), 0);
            int theirHits = match.getTotalHits().getOrDefault(otherTeam.getFirstMember(), 0);
            scores.add("&bYou" + "&7:" + "&f " + yourHits + "&f/" + BoxingRules.HIT_LIMIT + " Hits");
            scores.add("&b" + opponentName + "&7:" + "&f" + theirHits + "&f/" + BoxingRules.HIT_LIMIT + " Hits");
            scores.add("");
        }
        if (opponent != null) {
            scores.add("&fTheir Ping&7: &b" + PlayerUtils.getPing(opponent) + "ms");
        }
        scores.add("&fYour Ping&7: &b" + PlayerUtils.getPing(player) + "ms");

        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        if (!MicetPvP.getInstance().getPartyHandler().hasParty(player)) {
            ScoreboardHelper.addSeparatorLong(scores);
        } else {
            ScoreboardHelper.addSeparatorLong(scores);
        }
    }

    private void renderPartyFFA(LinkedList<String> scores, Match match, Player player) {
        ScoreboardHelper.addSeparator(scores);
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("&fPing&7: &b" + PlayerUtils.getPing(player));

        // Players Left / Total
        int total = 0;
        int alive = 0;
        for (MatchTeam team : match.getTeams()) {
            total += team.getAllMembers().size();
            alive += team.getAliveMembers().size();
        }
        scores.add("&fPlayers Left&7: &b" + alive + "&f/&b" + total);

        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private void renderPartySplit(LinkedList<String> scores, Match match, Player player) {
        MatchTeam ourTeam = match.getTeam(player.getUniqueId());
        MatchTeam otherTeam = match.getTeams().get(0) == ourTeam ? match.getTeams().get(1) : match.getTeams().get(0);

        ScoreboardHelper.addSeparator(scores);
        scores.add(
                "&fYour Team Left&7: &b" + ourTeam.getAliveMembers().size() + "&8/&b" + ourTeam.getAllMembers().size());
        scores.add("&fEnemy Team Left&7: &b" + otherTeam.getAliveMembers().size() + "&8/&b"
                + otherTeam.getAllMembers().size());
        scores.add(" ");
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("&fPing&7: &b" + PlayerUtils.getPing(player));
        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private void renderPartyVsParty(LinkedList<String> scores, Match match, Player player) {
        MatchTeam ourTeam = match.getTeam(player.getUniqueId());
        MatchTeam otherTeam = match.getTeams().get(0) == ourTeam ? match.getTeams().get(1) : match.getTeams().get(0);

        String enemyOwnerName = MicetPvP.getInstance().getUuidCache().name(otherTeam.getFirstMember());

        ScoreboardHelper.addSeparator(scores);
        scores.add("&fEnemy Team&7: &b" + enemyOwnerName + "&3's Party");
        scores.add(
                "&fYour Team Left&7: &b" + ourTeam.getAliveMembers().size() + "&8/&b" + ourTeam.getAllMembers().size());
        scores.add("&fEnemy Team Left&7: &b" + otherTeam.getAliveMembers().size() + "&8/&b"
                + otherTeam.getAllMembers().size());
        scores.add(" ");
        scores.add("&fPing&7: &b" + PlayerUtils.getPing(player));
        scores.add("&fDuration&7: &b" + getDuration(match));
        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private void renderSpectator(LinkedList<String> scores, Match match) {
        ScoreboardHelper.addSeparator(scores);
        scores.add("&b&lSpectating");
        scores.add("&fKit&7: &b" + match.getKitType().getDisplayName());

        List<MatchTeam> teams = match.getTeams();
        if (teams.size() == 2 && !match.getContext().isPartyFfa()) {
            MatchTeam team1 = teams.get(0);
            MatchTeam team2 = teams.get(1);
            scores.add("&fTeam 1 Left&7: &b" + team1.getAliveMembers().size());
            scores.add("&fTeam 2 Left&7: &b" + team2.getAliveMembers().size());
        } else {
            int alive = 0;
            for (MatchTeam team : teams)
                alive += team.getAliveMembers().size();
            scores.add("&fPlayers Left&7: &b" + alive);
        }

        scores.add("&fFight duration&7: &b" + getDuration(match));
        scores.add("");
        scores.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(scores);
    }

    private String getDuration(Match match) {
        Date startedAt = match.getStartedAt();
        Date endedAt = match.getEndedAt();

        if (startedAt == null)
            return "00:00";

        return TimeUtils.formatLongIntoMMSS(ChronoUnit.SECONDS.between(
                startedAt.toInstant(),
                endedAt == null ? Instant.now() : endedAt.toInstant()));
    }
}
