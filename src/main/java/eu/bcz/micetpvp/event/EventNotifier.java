package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Localized chat announcer for Events and Tournaments.
 * Public invitations render as a single concise line + clickable [Click to Join].
 */
public final class EventNotifier {

    private EventNotifier() {
    }

    public static void broadcastPublicEventInvite(EventSession session) {
        String eventSummary = session.getOptions().formatShortSummary(session.getType());
        for (Player player : Bukkit.getOnlinePlayers()) {
            String eventName = EventMenuText.name(player, session.getType());
            String prefix = MenuText.text(player, "event.public-invite-event",
                    session.getHostName(), eventName, eventSummary);
            sendClickableJoin(player, prefix, session.getId(), eventName);
        }
        sendConsole(MenuText.text((CommandSender) null,
                "event.public-invite-event", session.getHostName(),
                EventMenuText.name(null, session.getType()), eventSummary) + "/event join " + session.getId());
    }

    public static void broadcastPublicTournamentInvite(EventSession session, String kitName,
                                                       int teamSize, int currentTeams, int requiredTeams) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!shouldReceiveJoinAnnouncement(player, session)) {
                continue;
            }
            String prefix = MenuText.text(player, "event.public-invite-tournament",
                    session.getHostName(), kitName, teamSize, currentTeams, requiredTeams);
            sendClickableJoin(player, prefix, session.getId(), kitName);
        }
        sendConsole(MenuText.text((CommandSender) null,
                "event.public-invite-tournament", session.getHostName(), kitName,
                teamSize, currentTeams, requiredTeams) + "/event join " + session.getId());
    }

    private static void sendClickableJoin(Player player, String prefixText, int sessionId, String eventLabel) {
        TextComponent root = new TextComponent("");
        for (BaseComponent part : TextComponent.fromLegacyText(prefixText)) {
            root.addExtra(part);
        }
        String buttonLabel = MenuText.text(player, "event.click-to-join");
        String hoverText = MenuText.text(player, "event.click-to-join-hover", sessionId, eventLabel);
        ClickEvent click = new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/event join " + sessionId);
        HoverEvent hover = new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(hoverText));
        for (BaseComponent part : TextComponent.fromLegacyText(buttonLabel)) {
            part.setClickEvent(click);
            part.setHoverEvent(hover);
            root.addExtra(part);
        }
        player.spigot().sendMessage(root);
    }

    public static void sendClickableSpectate(Player viewer, String lineText, String targetPlayerName) {
        TextComponent root = new TextComponent("");
        for (BaseComponent part : TextComponent.fromLegacyText(lineText + " ")) {
            root.addExtra(part);
        }
        String buttonLabel = MenuText.text(viewer, "event.click-to-spectate");
        String hoverText = MenuText.text(viewer, "event.click-to-spectate-hover");
        ClickEvent click = new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/spectate " + targetPlayerName);
        HoverEvent hover = new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(hoverText));
        for (BaseComponent part : TextComponent.fromLegacyText(buttonLabel)) {
            part.setClickEvent(click);
            part.setHoverEvent(hover);
            root.addExtra(part);
        }
        viewer.spigot().sendMessage(root);
    }

    public static void broadcastTournamentAnnouncement(EventSession session, Set<UUID> involvedPlayers,
                                                       String key, Object... args) {
        if (session.getScope() == EventScope.PARTY) {
            sendToMembers(involvedPlayers, key, args);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if ((involvedPlayers != null && involvedPlayers.contains(uuid))
                    || session.isMemberOrSpectator(uuid)
                    || getSetting(player, Setting.SEE_TOURNAMENT_JOIN_MESSAGE)) {
                MenuText.send(player, key, args);
            }
        }
        sendConsole(MenuText.text((CommandSender) null, key, args));
    }

    public static void broadcastTournamentElimination(EventSession session, Collection<UUID> loserMembers,
                                                      Set<UUID> involvedPlayers, String key, Object... args) {
        if (session.getScope() == EventScope.PARTY) {
            sendToMembers(involvedPlayers, key, args);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if ((loserMembers != null && loserMembers.contains(uuid))
                    || getSetting(player, Setting.SEE_TOURNAMENT_ELIMINATION_MESSAGES)) {
                MenuText.send(player, key, args);
            }
        }
        sendConsole(MenuText.text((CommandSender) null, key, args));
    }

    public static void broadcastGlobalOrSession(EventSession session, String key, Object... args) {
        if (session.getScope() == EventScope.PARTY) {
            session.sendLocalized(key, args);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (session.isMemberOrSpectator(player.getUniqueId())
                    || getSetting(player, Setting.SEE_TOURNAMENT_JOIN_MESSAGE)) {
                MenuText.send(player, key, args);
            }
        }
        sendConsole(MenuText.text((CommandSender) null, key, args));
    }

    public static void broadcastAllOnline(String key, Object... args) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            MenuText.send(player, key, args);
        }
        sendConsole(MenuText.text((CommandSender) null, key, args));
    }

    private static void sendConsole(String message) {
        if (Bukkit.getServer() != null && Bukkit.getConsoleSender() != null) {
            Bukkit.getConsoleSender().sendMessage(message);
        }
    }

    public static void sendToMembers(Collection<UUID> members, String key, Object... args) {
        if (members == null) {
            return;
        }
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                MenuText.send(player, key, args);
            }
        }
    }

    private static boolean shouldReceiveJoinAnnouncement(Player player, EventSession session) {
        if (session.isMemberOrSpectator(player.getUniqueId())) {
            return true;
        }
        return getSetting(player, Setting.SEE_TOURNAMENT_JOIN_MESSAGE);
    }

    private static boolean getSetting(Player player, Setting setting) {
        MicetPvP plugin = MicetPvP.getInstance();
        SettingHandler handler = plugin == null ? null : plugin.getSettingHandler();
        return handler != null && handler.getSetting(player, setting);
    }
}
