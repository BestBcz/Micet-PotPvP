package eu.bcz.micetpvp.tournament;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import lombok.Getter;
import mkremins.fanciful.FancyMessage;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.stream.Collectors;

public class Tournament {

    @Getter
    private int currentRound = -1;
    @Getter
    private int requiredPartiesToStart;

    @Getter
    private List<Party> activeParties = Lists.newArrayList();
    private List<Party> lost = Lists.newArrayList();

    @Getter
    private int requiredPartySize;
    @Getter
    private KitType type;
    @Getter private final eu.bcz.micetpvp.nomisplace.KbSelection kbSelection;
    @Getter private final eu.bcz.micetpvp.builduhc.BuildUhcMode buildUhcMode;

    @Getter
    private List<Match> matches = Lists.newArrayList();

    @Getter
    private int beginNextRoundIn = 31;

    // We do this because players can leave a party or the server during the
    // tournament
    // We will need to ensure that at the end of the tournament we clear this
    // (or make sure the Tournament object is unreachable)
    private Map<UUID, Party> partyMap = Maps.newHashMap();

    @Getter
    private TournamentStage stage = TournamentStage.WAITING_FOR_TEAMS;

    @Getter
    private long roundStartedAt;

    public Tournament(KitType type, int partySize, int requiredPartiesToStart) {
        this(type, partySize, requiredPartiesToStart, null);
    }

    public Tournament(KitType type, int partySize, int requiredPartiesToStart,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        this(type, partySize, requiredPartiesToStart, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public Tournament(KitType type, int partySize, int requiredPartiesToStart,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        this.type = type;
        this.kbSelection = kbSelection;
        this.buildUhcMode = java.util.Objects.requireNonNull(mode, "buildUhcMode");
        this.requiredPartySize = partySize;
        this.requiredPartiesToStart = requiredPartiesToStart;
    }

    public void addParty(Party party) {
        activeParties.add(party);
        checkActiveParties();
        joinedTournament(party);
        checkStart();
    }

    public boolean isInTournament(Party party) {
        return activeParties.contains(party);
    }

    /** Sends announcements to opted-in players and the teams involved in this tournament. */
    public void broadcastMessage(String message) {
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID playerId = player.getUniqueId();
            if (settingHandler.getSetting(player, Setting.SEE_TOURNAMENT_JOIN_MESSAGE)
                    || partyMap.containsKey(playerId)
                    || activeParties.stream().anyMatch(party -> party.isMember(playerId))
                    || lost.stream().anyMatch(party -> party.isMember(playerId))) {
                player.sendMessage(message);
            }
        }
        Bukkit.getConsoleSender().sendMessage(message);
    }

    public void check() {
        checkActiveParties();
        populatePartyMap();
        checkMatches();

        if (matches.stream().anyMatch(s -> s != null && s.getState() != MatchState.TERMINATED))
            return; // We don't want to advance to the next round if any matches are ongoing
        matches.clear();

        if (currentRound == -1)
            return;

        if (activeParties.isEmpty()) {
            if (lost.isEmpty()) {
                stage = TournamentStage.FINISHED;
                MicetPvP.getInstance().getTournamentHandler().setTournament(null);
                return;
            }

            // shouldn't happen, meant that the two last parties disconnected at the last
            // second
            broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &eThe tournament's last two teams forfeited. Winner by default: &d"
                            + PatchedPlayerUtils.getFormattedName((lost.get(lost.size() - 1)).getLeader())
                            + "&e's team!"));
            MicetPvP.getInstance().getTournamentHandler().setTournament(null); // Removes references to this
                                                                                // tournament, will get cleaned up by GC
            stage = TournamentStage.FINISHED;
            return;
        }

        if (activeParties.size() == 1) {
            Party party = activeParties.get(0);
            if (party.getMembers().size() == 1) {
                repeatMessage(
                        ChatColor.translateAlternateColorCodes('&', "&9[Tournament] &b&l"
                                + PatchedPlayerUtils.getFormattedName(party.getLeader()) + " &ewon the tournament!"),
                        4, 2);
            } else if (party.getMembers().size() == 2) {
                Iterator<UUID> membersIterator = party.getMembers().iterator();
                UUID[] members = new UUID[] { membersIterator.next(), membersIterator.next() };
                repeatMessage(
                        ChatColor.translateAlternateColorCodes('&',
                                "&9[Tournament] &b&l" + PatchedPlayerUtils.getFormattedName(members[0]) + " &eand &b&l"
                                        + PatchedPlayerUtils.getFormattedName(members[1]) + " &ewon the tournament!"),
                        4, 2);
            } else {
                repeatMessage(ChatColor.translateAlternateColorCodes('&', "&9[Tournament] &b&l"
                        + PatchedPlayerUtils.getFormattedName(party.getLeader()) + "&e's team won the tournament!"), 4,
                        2);
            }

            activeParties.clear();
            MicetPvP.getInstance().getTournamentHandler().setTournament(null);
            stage = TournamentStage.FINISHED;
            return;
        }

        if (--beginNextRoundIn >= 1) {
            switch (beginNextRoundIn) {
                case 30:
                case 15:
                case 10:
                case 5:
                case 4:
                case 3:
                case 2:
                case 1:
                    if (currentRound == 0) {
                        broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                                "&9[Tournament] &eThe &d&ltournament &ewill begin in &d" + beginNextRoundIn
                                        + " &esecond" + (beginNextRoundIn == 1 ? "" : "s") + "."));
                    } else {
                        broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                                "&9[Tournament] &d&lRound #" + (currentRound + 1) + " &ewill begin in &d"
                                        + beginNextRoundIn + " &esecond" + (beginNextRoundIn == 1 ? "" : "s") + "."));
                    }
            }

            if (beginNextRoundIn == 30 && currentRound == 0) {
                broadcastMessage(ChatColor.RED.toString() + ChatColor.BOLD
                        + "Only donators can join the tournament beyond this point! Only donators can join the tournament beyond this point!");
            }

            stage = TournamentStage.COUNTDOWN;
            return;
        }

        startRound();
    }

    private void checkActiveParties() {
        Set<UUID> realParties = MicetPvP.getInstance().getPartyHandler().getParties().stream().map(Party::getPartyId)
                .collect(Collectors.toSet());
        Iterator<Party> activePartyIterator = activeParties.iterator();
        while (activePartyIterator.hasNext()) {
            Party activeParty = activePartyIterator.next();
            if (!realParties.contains(activeParty.getPartyId())) {
                activePartyIterator.remove();
                if (!lost.contains(activeParty)) {
                    lost.add(activeParty);
                }
            }
        }
    }

    private void repeatMessage(String message, int times, int interval) {
        new BukkitRunnable() {

            private int runs = times;

            @Override
            public void run() {
                if (0 <= --runs) {
                    broadcastMessage(message);
                } else {
                    cancel();
                }
            }
        }.runTaskTimer(MicetPvP.getInstance(), 0, interval * 20);
    }

    public void checkStart() {
        if (activeParties.size() == requiredPartiesToStart) {
            start();
        }
    }

    public void start() {
        if (currentRound == -1) {
            currentRound = 0;
        }
    }

    private void joinedTournament(Party party) {
        broadcastJoinMessage(party);
    }

    private void populatePartyMap() {
        activeParties.forEach(p -> p.getMembers().forEach(u -> {
            partyMap.put(u, p);
        }));
    }

    private void startRound() {
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(type, kbSelection, null)) {
            broadcastMessage(ChatColor.RED + "Tournament stopped: selected KB profile is missing.");
            stage = TournamentStage.FINISHED;
            MicetPvP.getInstance().getTournamentHandler().setTournament(null);
            return;
        }
        beginNextRoundIn = 31;
        // Next round has begun...

        broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                "&9[Tournament] &d&lRound #" + ++currentRound + " &ehas begun. Good luck!"));
        broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                "&9[Tournament] &eUse &b/status &eto see who is fighting."));

        List<Party> oldPartyList = Lists.newArrayList(activeParties);
        // Collections.shuffle(oldPartyList);
        // Doing it this way will ensure that the tournament runs BUT if one party
        // disconnects every round, the bottom party could get to the final round
        // without
        // winning a single duel. Could shuffle? But would remove the predictability &
        // pseudo-bracket system
        while (1 < oldPartyList.size()) {
            Party firstParty = oldPartyList.remove(0);
            Party secondParty = oldPartyList.remove(0);

            matches.add(MicetPvP.getInstance().getMatchHandler().startMatch(
                    ImmutableList.of(new MatchTeam(firstParty.getMembers()), new MatchTeam(secondParty.getMembers())),
                    type, false, false,
                    eu.bcz.micetpvp.match.MatchContext.GENERIC.withKbSelection(kbSelection).withBuildUhcMode(buildUhcMode)));
        }

        if (oldPartyList.size() == 1) {
            Party byeParty = oldPartyList.get(0);
            byeParty.message(ChatColor.RED
                    + "There were an odd number of teams in this round - so your team has advanced to the next round.");
            byeParty.message(ChatColor.YELLOW + "You can use " + ChatColor.AQUA + "/status" + ChatColor.YELLOW
                    + " to find a match to spectate while you wait!");
        }

        stage = TournamentStage.IN_PROGRESS;
        roundStartedAt = System.currentTimeMillis();
    }

    private void checkMatches() {
        Iterator<Match> matchIterator = matches.iterator();
        while (matchIterator.hasNext()) {
            Match match = matchIterator.next();
            if (match == null) {
                matchIterator.remove();
                continue;
            }

            if (match.getState() != MatchState.TERMINATED)
                continue;
            MatchTeam winner = match.getWinner();
            if (winner == null) {
                // A duration-limit draw must not arbitrarily eliminate either
                // party. Keeping both active causes them to be paired again.
                matchIterator.remove();
                continue;
            }
            List<MatchTeam> losers = Lists.newArrayList(match.getTeams());
            losers.remove(winner);
            MatchTeam loser = losers.get(0);
            Party loserParty = partyMap.get(loser.getFirstMember());
            if (loserParty != null) {
                activeParties.remove(loserParty);
                broadcastEliminationMessage(loserParty);
                lost.add(loserParty);
                matchIterator.remove();
            }
        }
    }

    public void broadcastJoinMessage() {
        int teamSize = this.getRequiredPartySize();
        int requiredTeams = this.getRequiredPartiesToStart();

        int multiplier = teamSize < 3 ? teamSize : 1;

        if (this.getCurrentRound() != -1)
            return;

        broadcastMessage("");
        broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███████"));
        broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                " &7█&b█████&7█ &bTournament&7: &f" + this.getType().getId()));
        broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███ &bPlayers&7: &f"
                + (this.activeParties.size() * multiplier) + "/" + (requiredTeams * multiplier)));
        broadcastMessage(ChatColor.translateAlternateColorCodes('&',
                " &7███&b█&7███ &bTeam Size&7: &f" + this.getRequiredPartySize()));
        broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███"));
        broadcastMessage(
                ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███ &bUse &f/join &bto enter the tournament."));
        broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███████"));
        broadcastMessage("");
    }

    private void broadcastJoinMessage(Party joiningParty) {
        if (getCurrentRound() != -1) {
            // donor join
            FancyMessage message;
            if (joiningParty.getMembers().size() == 1) {
                message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                        "&9[Tournament] &6&lDONOR ONLY &e- &d"
                                + PatchedPlayerUtils.getFormattedName(joiningParty.getLeader())
                                + "&e has &ejoined the &dTournament&e. &7(" + activeParties.size() + "/"
                                + requiredPartiesToStart + ")"));
            } else if (joiningParty.getMembers().size() == 2) {
                Iterator<UUID> membersIterator = joiningParty.getMembers().iterator();
                message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                        "&9[Tournament] &6&lDONOR ONLY &e- &d"
                                + PatchedPlayerUtils.getFormattedName(membersIterator.next()) + "&e &7and &d"
                                + PatchedPlayerUtils.getFormattedName(membersIterator.next())
                                + "&e have joined the &dTournament&e. &7(" + activeParties.size() * 2 + "/"
                                + requiredPartiesToStart * 2 + ")"));
            } else {
                message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                        "&9[Tournament] &6&lDONOR ONLY &e- &d"
                                + PatchedPlayerUtils.getFormattedName(joiningParty.getLeader())
                                + "&e's team has joined the &dTournament&e. &7(" + activeParties.size() + "/"
                                + requiredPartiesToStart + ")"));
            }

            message.tooltip(ChatColor.translateAlternateColorCodes('&',
                    "&eOnly donators can join during the tournament countdown. Purchase a rank at &d "
                            + (MicetPvP.getInstance().getDominantColor() == ChatColor.LIGHT_PURPLE ? "Revils.eu/store"
                                    : "Revils.eu/store")
                            + "&e."));
            SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (joiningParty.isMember(player.getUniqueId())
                        || settingHandler.getSetting(player, Setting.SEE_TOURNAMENT_JOIN_MESSAGE)) {
                    message.send(player);
                }
            }
            return;
        }

        FancyMessage message;
        if (joiningParty.getMembers().size() == 1) {
            message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &d" + PatchedPlayerUtils.getFormattedName(joiningParty.getLeader())
                            + "&e has joined the &dTournament&e. &7(" + activeParties.size() + "/"
                            + requiredPartiesToStart + ")"));
        } else if (joiningParty.getMembers().size() == 2) {
            Iterator<UUID> membersIterator = joiningParty.getMembers().iterator();
            message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &d" + PatchedPlayerUtils.getFormattedName(membersIterator.next()) + "&e and &d"
                            + PatchedPlayerUtils.getFormattedName(membersIterator.next())
                            + "&e have joined the &dTournament&e. &7(" + activeParties.size() * 2 + "/"
                            + requiredPartiesToStart * 2 + ")"));
        } else {
            message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &d" + PatchedPlayerUtils.getFormattedName(joiningParty.getLeader())
                            + "&e's team has joined the &dTournament&7. &7(" + activeParties.size() + "/"
                            + requiredPartiesToStart + ")"));
        }

        message.command("/djm");
        message.tooltip(ChatColor.translateAlternateColorCodes('&', "&6&lCLICK &6to hide this message."));

        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (joiningParty.isMember(player.getUniqueId())
                    || settingHandler.getSetting(player, Setting.SEE_TOURNAMENT_JOIN_MESSAGE)) {
                message.send(player);
            }
        }
    }

    private void broadcastEliminationMessage(Party loserParty) {
        FancyMessage message;
        int multiplier = requiredPartySize < 3 ? requiredPartySize : 1;
        if (loserParty.getMembers().size() == 1) {
            message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &c" + PatchedPlayerUtils.getFormattedName(loserParty.getLeader())
                            + "&e has been eliminated. &7(" + activeParties.size() * multiplier + "/"
                            + requiredPartiesToStart * multiplier + ")"));
        } else if (loserParty.getMembers().size() == 2) {
            Iterator<UUID> membersIterator = loserParty.getMembers().iterator();
            message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &c" + PatchedPlayerUtils.getFormattedName(membersIterator.next()) + "&e and &c"
                            + PatchedPlayerUtils.getFormattedName(membersIterator.next()) + " &ewere eliminated. &7("
                            + activeParties.size() * multiplier + "/" + requiredPartiesToStart * multiplier + ")"));
        } else {
            message = new FancyMessage(ChatColor.translateAlternateColorCodes('&',
                    "&9[Tournament] &c" + PatchedPlayerUtils.getFormattedName(loserParty.getLeader())
                            + "&e's team has been eliminated. &7(" + activeParties.size() * multiplier + "/"
                            + requiredPartiesToStart * multiplier + ")"));
        }

        message.command("/dem");
        message.tooltip(ChatColor.translateAlternateColorCodes('&', "&6&lCLICK &6to hide this message."));
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (loserParty.isMember(player.getUniqueId())
                    || settingHandler.getSetting(player, Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES)) {
                message.send(player);
            }
        }
    }

    @Command(names = { "djm" })
    public static void joinMessages(Player sender) {
        boolean oldValue = MicetPvP.getInstance().getSettingHandler().getSetting(sender,
                Setting.SEE_TOURNAMENT_JOIN_MESSAGE);
        if (!oldValue) {
            sender.sendMessage(ChatColor.RED + "You have already disabled tournament join messages.");
            return;
        }

        MicetPvP.getInstance().getSettingHandler().updateSetting(sender, Setting.SEE_TOURNAMENT_JOIN_MESSAGE, false);
        sender.sendMessage(ChatColor.YELLOW + "You have " + ChatColor.RED + "disabled" + ChatColor.YELLOW
                + " tournament join messages.");
    }

    @Command(names = { "dem" })
    public static void eliminationMessages(Player sender) {
        boolean oldValue = MicetPvP.getInstance().getSettingHandler().getSetting(sender,
                Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES);
        if (!oldValue) {
            sender.sendMessage(ChatColor.RED + "You have already disabled tournament elimination messages.");
            return;
        }

        MicetPvP.getInstance().getSettingHandler().updateSetting(sender, Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES,
                false);
        sender.sendMessage(ChatColor.YELLOW + "You have " + ChatColor.RED + "disabled" + ChatColor.YELLOW
                + " tournament elimination messages.");
    }

    public enum TournamentStage {
        WAITING_FOR_TEAMS,
        COUNTDOWN,
        IN_PROGRESS,
        FINISHED
    }
}
