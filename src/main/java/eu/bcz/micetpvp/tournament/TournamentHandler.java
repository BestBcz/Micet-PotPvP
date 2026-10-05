package eu.bcz.micetpvp.tournament;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.MicetPvPLang;
import mkremins.fanciful.FancyMessage;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.Party;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class TournamentHandler {

    @Getter
    @Setter
    private Tournament tournament = null;
    private static TournamentHandler instance;

    public TournamentHandler() {
        instance = this;
        MicetPvP.getInstance().commandHandler.registerClass(this.getClass());
        Bukkit.getScheduler().scheduleSyncRepeatingTask(MicetPvP.getInstance(), () -> {
            if (tournament != null)
                tournament.check();
        }, 20L, 20L);
    }

    public boolean isInTournament(Party party) {
        return tournament != null && tournament.isInTournament(party);
    }

    public boolean isInTournament(Match match) {
        return tournament != null && tournament.getMatches().contains(match);
    }

    @Command(names = { "tournament start" }, permission = "tournament.create")
    public static void tournamentCreate(CommandSender sender, @Param(name = "kit-type") KitType type,
            @Param(name = "teamSize") int teamSize, @Param(name = "requiredTeams") int requiredTeams,
            @Param(name = "selection", defaultValue = "none", wildcard = true) String kbArgs) {
        if (instance.getTournament() != null) {
            sender.sendMessage(ChatColor.RED + "There's already an ongoing tournament!");
            return;
        }

        if (type == null) {
            sender.sendMessage(ChatColor.RED + "Kit type not found!");
            return;
        }

        if (teamSize < 1 || 10 < teamSize) {
            sender.sendMessage(ChatColor.RED + "Invalid team size range. Acceptable inputs: 1 -> 10");
            return;
        }

        if (requiredTeams < 4) {
            sender.sendMessage(ChatColor.RED + "Required teams must be at least 4.");
            return;
        }

        if (eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(type)) {
            if (sender instanceof Player) {
                eu.bcz.micetpvp.nomisplace.NoMisplaceKb.choose((Player) sender, type,
                        kb -> createTournament(sender, type, teamSize, requiredTeams, kb));
                return;
            }
            try {
                createTournament(sender, type, teamSize, requiredTeams,
                        eu.bcz.micetpvp.nomisplace.NoMisplaceKb.parseConsole(kbArgs));
            } catch (IllegalArgumentException exception) {
                sender.sendMessage(ChatColor.RED + exception.getMessage());
            }
            return;
        }
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(type)) {
            if (sender instanceof Player) {
                eu.bcz.micetpvp.builduhc.BuildUhcRules.choose((Player) sender, type,
                        mode -> createTournament(sender, type, teamSize, requiredTeams, null, mode));
                return;
            }
            try {
                eu.bcz.micetpvp.builduhc.BuildUhcMode mode = "none".equalsIgnoreCase(kbArgs)
                        ? eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL
                        : eu.bcz.micetpvp.builduhc.BuildUhcMode.parse(kbArgs);
                createTournament(sender, type, teamSize, requiredTeams, null, mode);
            } catch (IllegalArgumentException exception) {
                sender.sendMessage(ChatColor.RED + exception.getMessage());
            }
            return;
        }
        createTournament(sender, type, teamSize, requiredTeams, null);
    }

    private static void createTournament(CommandSender sender, KitType type, int teamSize, int requiredTeams,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        createTournament(sender, type, teamSize, requiredTeams, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    private static void createTournament(CommandSender sender, KitType type, int teamSize, int requiredTeams,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (instance.getTournament() != null) {
            sender.sendMessage(ChatColor.RED + "There's already an ongoing tournament!");
            return;
        }
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(type, kbSelection, sender)) return;

        Tournament tournament = new Tournament(type, teamSize, requiredTeams, kbSelection, mode);
        instance.setTournament(tournament);

        tournament.broadcastMessage("");
        if (kbSelection != null)
            tournament.broadcastMessage(ChatColor.GRAY + "Tournament KB: " + kbSelection.getDisplayName());
        if (eu.bcz.micetpvp.builduhc.BuildUhcRules.isKit(type))
            tournament.broadcastMessage(ChatColor.GRAY + "Tournament 玩法: " + mode.getDisplayName());
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███████"));
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7█&b█████&7█"));
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███ &eA tournament has"));
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███ &estarted! Type"));
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███ &d/join &e to play."));
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███&b█&7███"));
        tournament.broadcastMessage(ChatColor.translateAlternateColorCodes('&', " &7███████"));
        tournament.broadcastMessage("");

        new BukkitRunnable() {
            @Override
            public void run() {
                if (instance.getTournament() == tournament) {
                    tournament.broadcastJoinMessage();
                } else {
                    cancel();
                }
            }
        }.runTaskTimer(MicetPvP.getInstance(), 60 * 20, 60 * 20);
    }

    @Command(names = { "tournament join", "join", "jointournament" })
    public static void tournamentJoin(Player sender) {

        if (instance.getTournament() == null) {
            sender.sendMessage(ChatColor.RED + "There is no running tournament to join.");
            return;
        }

        int tournamentTeamSize = instance.getTournament().getRequiredPartySize();

        if ((instance.getTournament().getCurrentRound() != -1 || instance.getTournament().getBeginNextRoundIn() != 31)
                && (instance.getTournament().getCurrentRound() != 0
                        || !sender.hasPermission("tournaments.joinduringcountdown"))) {
            sender.sendMessage(ChatColor.RED + "This tournament is already in progress.");
            return;
        }

        Party senderParty = MicetPvP.getInstance().getPartyHandler().getParty(sender);
        if (senderParty == null) {
            if (tournamentTeamSize == 1) {
                senderParty = MicetPvP.getInstance().getPartyHandler().getOrCreateParty(sender); // Will auto put them
                                                                                                  // in a party
            } else {
                sender.sendMessage(ChatColor.RED + "You don't have a team to join the tournament with!");
                return;
            }
        }

        int notInLobby = 0;
        int queued = 0;
        for (UUID member : senderParty.getMembers()) {
            if (!MicetPvP.getInstance().getLobbyHandler().isInLobby(Bukkit.getPlayer(member))) {
                notInLobby++;
            }

            if (MicetPvP.getInstance().getQueueHandler().getQueueEntry(member) != null) {
                queued++;
            }
        }

        if (notInLobby != 0) {
            sender.sendMessage(ChatColor.RED.toString() + notInLobby + "member" + (notInLobby == 1 ? "" : "s")
                    + " of your team aren't in the lobby.");
            return;
        }

        if (queued != 0) {
            sender.sendMessage(ChatColor.RED.toString() + notInLobby + "member" + (notInLobby == 1 ? "" : "s")
                    + " of your team are currently queued.");
            return;
        }

        if (!senderParty.getLeader().equals(sender.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "You must be the leader of your team to join the tournament.");
            return;
        }

        if (instance.isInTournament(senderParty)) {
            sender.sendMessage(ChatColor.RED + "Your team is already in the tournament!");
            return;
        }

        if (senderParty.getMembers().size() != instance.getTournament().getRequiredPartySize()) {
            sender.sendMessage(ChatColor.RED + "You need exactly " + instance.getTournament().getRequiredPartySize()
                    + " members in your party to join the tournament.");
            return;
        }

        if (senderParty.getMembers().size() != instance.getTournament().getRequiredPartySize()) {
            senderParty.disband();
            sender.sendMessage(
                    ChatColor.RED + "Your party exceeded the required members amount to join the tournament.");
            sender.sendMessage(ChatColor.RED + "Your party has " + senderParty.getMembers().size()
                    + " members, and the tournament requires only " + instance.getTournament().getRequiredPartySize()
                    + " members.");
            return;
        }

        if (MicetPvP.getInstance().getQueueHandler().getQueueEntry(senderParty) != null) {
            sender.sendMessage(ChatColor.RED + "You can't join the tournament if your party is currently queued.");
            return;
        }

        senderParty.message(ChatColor.GREEN + "Joined the tournament.");
        instance.getTournament().addParty(senderParty);
    }

    @Command(names = { "tournament status", "tstatus", "status" })
    public static void tournamentStatus(CommandSender sender) {
        if (instance.getTournament() == null) {
            sender.sendMessage(ChatColor.RED + "There is no ongoing tournament to get the status of.");
            return;
        }

        sender.sendMessage(MicetPvPLang.LONG_LINE);
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', "&b&lLive Tournament Fights&7:"));
        sender.sendMessage("");
        List<Match> ongoingMatches = instance.getTournament().getMatches().stream()
                .filter(m -> m.getState() != MatchState.TERMINATED).collect(Collectors.toList());

        for (Match match : ongoingMatches) {
            MatchTeam firstTeam = match.getTeams().get(0);
            MatchTeam secondTeam = match.getTeams().get(1);

            String name;
            if (firstTeam.getAllMembers().size() == 1) {
                name = "  " + ChatColor.GRAY + "▪ " + ChatColor.AQUA
                        + MicetPvP.getInstance().uuidCache.name(firstTeam.getFirstMember()) + ChatColor.YELLOW + " vs "
                        + ChatColor.AQUA + MicetPvP.getInstance().uuidCache.name(secondTeam.getFirstMember());
            } else {
                name = "  " + ChatColor.GRAY + "▪ " + ChatColor.AQUA
                        + MicetPvP.getInstance().uuidCache.name(firstTeam.getFirstMember()) + ChatColor.YELLOW
                        + "'s Team vs " + ChatColor.AQUA
                        + MicetPvP.getInstance().uuidCache.name(secondTeam.getFirstMember()) + ChatColor.YELLOW
                        + "'s Team";
            }

            if (sender instanceof Player) {
                new FancyMessage(name)
                        .tooltip(ChatColor.GREEN + "Click to spectate this match")
                        .command("/spectate " + MicetPvP.getInstance().uuidCache.name(firstTeam.getFirstMember()))
                        .send((Player) sender);
            } else {
                sender.sendMessage(name);
            }
        }
        sender.sendMessage(MicetPvPLang.LONG_LINE);
    }

    @Command(names = { "tournament cancel", "tcancel" }, permission = "op")
    public static void tournamentCancel(CommandSender sender) {
        if (instance.getTournament() == null) {
            sender.sendMessage(ChatColor.RED + "There is no running tournament to cancel.");
            return;
        }

        instance.getTournament().broadcastMessage(
                ChatColor.translateAlternateColorCodes('&', "&c&lThe tournament was cancelled by a staff member."));
        instance.setTournament(null);
    }

    @Command(names = { "tournament forcestart" }, permission = "op")
    public static void tournamentForceStart(CommandSender sender) {
        if (instance.getTournament() == null) {
            sender.sendMessage(ChatColor.RED + "There is no tournament to force start.");
            return;
        }

        if (instance.getTournament().getCurrentRound() != -1 || instance.getTournament().getBeginNextRoundIn() != 31) {
            sender.sendMessage(ChatColor.RED + "This tournament is already in progress.");
            return;
        }

        instance.getTournament().start();
        sender.sendMessage(ChatColor.GREEN + "Force started tournament.");
    }

}
