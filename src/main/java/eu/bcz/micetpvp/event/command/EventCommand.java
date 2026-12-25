package eu.bcz.micetpvp.event.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.builduhc.BuildUhcMode;
import eu.bcz.micetpvp.builduhc.BuildUhcRules;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventNotifier;
import eu.bcz.micetpvp.event.EventOptions;
import eu.bcz.micetpvp.event.EventScope;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.event.menu.ActiveEventsMenu;
import eu.bcz.micetpvp.event.menu.HostEventMenu;
import eu.bcz.micetpvp.event.menu.TournamentLiveMatchesMenu;
import eu.bcz.micetpvp.event.mode.TournamentMode;
import eu.bcz.micetpvp.event.mode.TournamentSpectatorController;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.List;

/**
 * Unified pure /event command tree replacing all legacy /host, /forceend, /tournament, /join, /status, /djm, /dem commands.
 */
public final class EventCommand {

    private EventCommand() {
    }

    @Command(names = { "event" }, permission = "")
    public static void help(CommandSender sender) {
        MenuText.send(sender, "event.help-header");
        MenuText.send(sender, "event.help-player");
        if (sender.isOp() || sender.hasPermission(EventType.ADMIN_PERMISSION)) {
            MenuText.send(sender, "event.help-admin");
        }
    }

    @Command(names = { "event host" }, permission = "")
    public static void host(Player sender) {
        if (!EventType.canHostAnyPublic(sender)) {
            MenuText.send(sender, "event.host-no-permission");
            return;
        }
        new HostEventMenu(EventScope.PUBLIC).openMenu(sender);
    }

    @Command(names = { "event party" }, permission = "")
    public static void partyHost(Player sender) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);
        if (party == null || !party.isLeader(sender.getUniqueId())) {
            MenuText.send(sender, "event.party-only-leader");
            return;
        }
        new HostEventMenu(EventScope.PARTY).openMenu(sender);
    }

    @Command(names = { "event list" }, permission = "")
    public static void list(Player sender) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        if (manager.getActivePublicSessions().isEmpty()) {
            MenuText.send(sender, "event.no-active-events");
            return;
        }
        new ActiveEventsMenu().openMenu(sender);
    }

    @Command(names = { "event join" }, permission = "")
    public static void join(Player sender, @Param(name = "id", defaultValue = "-1") int id) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        if (id > 0) {
            EventSession target = manager.getSessionById(id);
            if (target == null || target.getScope() != EventScope.PUBLIC) {
                MenuText.send(sender, "event.session-not-found", id);
                return;
            }
            manager.joinPublic(sender, target);
            return;
        }

        List<EventSession> recruiting = manager.getRecruitingPublicSessions();
        if (recruiting.size() == 1) {
            manager.joinPublic(sender, recruiting.get(0));
            return;
        }
        if (!manager.getActivePublicSessions().isEmpty()) {
            new ActiveEventsMenu().openMenu(sender);
            return;
        }
        MenuText.send(sender, "event.no-active-events");
    }

    @Command(names = { "event leave" }, permission = "")
    public static void leave(Player sender) {
        MicetPvP.getInstance().getEventManager().leave(sender);
    }

    @Command(names = { "event spectate" }, permission = "")
    public static void spectate(Player sender, @Param(name = "id", defaultValue = "-1") int id) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        if (id > 0) {
            EventSession target = manager.getSessionById(id);
            if (target == null || target.getScope() != EventScope.PUBLIC) {
                MenuText.send(sender, "event.session-not-found", id);
                return;
            }
            if (target.getType() == EventType.TOURNAMENT) {
                new TournamentLiveMatchesMenu(target).openMenu(sender);
            } else {
                manager.spectatePublic(sender, target);
            }
            return;
        }

        EventSession tournament = manager.getActivePublicTournament();
        if (tournament != null && tournament.getMode() instanceof TournamentMode
                && !((TournamentMode) tournament.getMode()).getLiveMatches().isEmpty()) {
            new TournamentLiveMatchesMenu(tournament).openMenu(sender);
            return;
        }
        if (!manager.getActivePublicSessions().isEmpty()) {
            new ActiveEventsMenu().openMenu(sender);
            return;
        }
        MenuText.send(sender, "event.no-active-events");
    }

    @Command(names = { "event status" }, permission = "")
    public static void status(CommandSender sender, @Param(name = "id", defaultValue = "-1") int id) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        EventSession session = null;
        if (id > 0) {
            session = manager.getSessionById(id);
            if (session == null) {
                MenuText.send(sender, "event.session-not-found", id);
                return;
            }
        } else {
            if (sender instanceof Player) {
                session = manager.getSession((Player) sender);
            }
            if (session == null) {
                session = manager.getActivePublicTournament();
            }
            if (session == null && !manager.getActivePublicSessions().isEmpty()) {
                session = manager.getActivePublicSessions().get(0);
            }
        }

        if (session == null) {
            MenuText.send(sender, "event.no-active-events");
            return;
        }

        if (session.getType() == EventType.TOURNAMENT && session.getMode() instanceof TournamentMode) {
            TournamentMode mode = (TournamentMode) session.getMode();
            sender.sendMessage(MicetPvPLang.LONG_LINE);
            MenuText.send(sender, "event.tournament-status-header",
                    Math.max(0, mode.getCurrentRound()), mode.getActiveTeamCount());
            List<Match> live = mode.getLiveMatches();
            if (live.isEmpty()) {
                MenuText.send(sender, "event.tournament-status-empty");
            } else {
                for (Match match : live) {
                    if (match.getTeams().size() < 2) {
                        continue;
                    }
                    MatchTeam first = match.getTeams().get(0);
                    MatchTeam second = match.getTeams().get(1);
                    String line = "  " + ChatColor.GRAY + "▪ " + ChatColor.AQUA
                            + TournamentSpectatorController.describeTeam(first)
                            + ChatColor.DARK_AQUA + " vs " + ChatColor.AQUA
                            + TournamentSpectatorController.describeTeam(second);
                    if (sender instanceof Player) {
                        String specTarget = MicetPvP.getInstance().getUuidCache().name(first.getFirstMember());
                        EventNotifier.sendClickableSpectate((Player) sender, line, specTarget);
                    } else {
                        sender.sendMessage(line);
                    }
                }
            }
            sender.sendMessage(MicetPvPLang.LONG_LINE);
            return;
        }

        sender.sendMessage(ChatColor.AQUA + EventMenuText.name(sender, session.getType())
                + ChatColor.GRAY + " (#" + session.getId() + ") - "
                + ChatColor.WHITE + session.getState().name()
                + ChatColor.GRAY + " [" + session.getParticipants().size() + "]");
    }

    @Command(names = { "event notify" }, permission = "")
    public static void notifyToggle(Player sender, @Param(name = "type") String type) {
        SettingHandler settings = MicetPvP.getInstance().getSettingHandler();
        if ("join".equalsIgnoreCase(type)) {
            boolean next = !settings.getSetting(sender, Setting.SEE_TOURNAMENT_JOIN_MESSAGE);
            settings.updateSetting(sender, Setting.SEE_TOURNAMENT_JOIN_MESSAGE, next);
            MenuText.send(sender, next ? "event.notify-join-enabled" : "event.notify-join-disabled");
        } else if ("elim".equalsIgnoreCase(type) || "elimination".equalsIgnoreCase(type)) {
            boolean next = !settings.getSetting(sender, Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES);
            settings.updateSetting(sender, Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES, next);
            MenuText.send(sender, next ? "event.notify-elim-enabled" : "event.notify-elim-disabled");
        } else {
            MenuText.send(sender, "event.notify-usage");
        }
    }

    @Command(names = { "event start tournament" }, permission = EventType.ADMIN_PERMISSION)
    public static void startTournament(CommandSender sender,
                                       @Param(name = "kit-type") KitType kit,
                                       @Param(name = "teamSize") int teamSize,
                                       @Param(name = "requiredTeams") int requiredTeams,
                                       @Param(name = "selection", defaultValue = "none", wildcard = true) String extraArgs) {
        if (kit == null) {
            MenuText.send(sender, "event.kit-not-found", "null");
            return;
        }
        EventManager manager = MicetPvP.getInstance().getEventManager();
        if (NoMisplaceKb.isKit(kit)) {
            if (sender instanceof Player) {
                NoMisplaceKb.choose((Player) sender, kit, kb -> {
                    EventOptions opts = EventOptions.builder()
                            .kit(kit).teamSize(teamSize).requiredTeams(requiredTeams).kbSelection(kb).build();
                    manager.hostPublicTournamentFromConsole(sender, opts);
                });
                return;
            }
            try {
                KbSelection kb = NoMisplaceKb.parseConsole(extraArgs);
                EventOptions opts = EventOptions.builder()
                        .kit(kit).teamSize(teamSize).requiredTeams(requiredTeams).kbSelection(kb).build();
                manager.hostPublicTournamentFromConsole(sender, opts);
            } catch (IllegalArgumentException ex) {
                sender.sendMessage(ChatColor.RED + ex.getMessage());
            }
            return;
        }
        if (BuildUhcRules.isKit(kit)) {
            if (sender instanceof Player) {
                BuildUhcRules.choose((Player) sender, kit, mode -> {
                    EventOptions opts = EventOptions.builder()
                            .kit(kit).teamSize(teamSize).requiredTeams(requiredTeams).buildUhcMode(mode).build();
                    manager.hostPublicTournamentFromConsole(sender, opts);
                });
                return;
            }
            try {
                BuildUhcMode mode = "none".equalsIgnoreCase(extraArgs)
                        ? BuildUhcMode.NORMAL
                        : BuildUhcMode.parse(extraArgs);
                EventOptions opts = EventOptions.builder()
                        .kit(kit).teamSize(teamSize).requiredTeams(requiredTeams).buildUhcMode(mode).build();
                manager.hostPublicTournamentFromConsole(sender, opts);
            } catch (IllegalArgumentException ex) {
                sender.sendMessage(ChatColor.RED + ex.getMessage());
            }
            return;
        }

        EventOptions opts = EventOptions.builder()
                .kit(kit).teamSize(teamSize).requiredTeams(requiredTeams).build();
        manager.hostPublicTournamentFromConsole(sender, opts);
    }

    @Command(names = { "event forcestart" }, permission = EventType.ADMIN_PERMISSION)
    public static void forceStart(CommandSender sender, @Param(name = "id", defaultValue = "-1") int id) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        EventSession target = resolveAdminTarget(manager, sender, id);
        if (target == null) {
            MenuText.send(sender, id > 0 ? "event.session-not-found" : "event.no-active-events", id);
            return;
        }
        manager.forceStart(sender, target);
    }

    @Command(names = { "event cancel" }, permission = EventType.ADMIN_PERMISSION)
    public static void cancel(CommandSender sender, @Param(name = "id", defaultValue = "-1") int id) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        EventSession target = resolveAdminTarget(manager, sender, id);
        if (target == null) {
            MenuText.send(sender, id > 0 ? "event.session-not-found" : "event.no-active-events", id);
            return;
        }
        manager.cancel(sender, target);
    }

    @Command(names = { "event npc set" }, permission = EventType.ADMIN_PERMISSION)
    public static void npcSet(Player sender) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        try {
            manager.getNpcManager().setNpcLocation(sender.getLocation());
            MenuText.send(sender, "event.npc-set");
        } catch (IOException ex) {
            sender.sendMessage(ChatColor.RED + "Failed to save NPC location: " + ex.getMessage());
        }
    }

    @Command(names = { "event npc remove" }, permission = EventType.ADMIN_PERMISSION)
    public static void npcRemove(CommandSender sender) {
        EventManager manager = MicetPvP.getInstance().getEventManager();
        try {
            if (manager.getNpcManager().removeNpc()) {
                MenuText.send(sender, "event.npc-removed");
            } else {
                MenuText.send(sender, "event.npc-not-set");
            }
        } catch (IOException ex) {
            sender.sendMessage(ChatColor.RED + "Failed to remove NPC: " + ex.getMessage());
        }
    }

    @Command(names = { "event reload" }, permission = EventType.ADMIN_PERMISSION)
    public static void reload(CommandSender sender) {
        MicetPvP.getInstance().getEventManager().reloadConfig();
        MenuText.send(sender, "event.config-reloaded");
    }

    private static EventSession resolveAdminTarget(EventManager manager, CommandSender sender, int id) {
        if (id > 0) {
            return manager.getSessionById(id);
        }
        if (sender instanceof Player) {
            EventSession own = manager.getSession((Player) sender);
            if (own != null) {
                return own;
            }
        }
        EventSession tournament = manager.getActivePublicTournament();
        if (tournament != null) {
            return tournament;
        }
        List<EventSession> active = manager.getActivePublicSessions();
        if (!active.isEmpty()) {
            return active.get(0);
        }
        List<EventSession> queued = manager.getQueuedPublicSessions();
        return queued.isEmpty() ? null : queued.get(0);
    }
}
