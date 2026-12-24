package eu.bcz.micetpvp.postmatchinv;

import com.google.common.base.Joiner;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.postmatchinv.listener.PostMatchInvGeneralListener;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.util.PatchedPlayerUtils;
import net.frozenorb.qlib.util.TimeUtils;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

public final class PostMatchInvHandler {

    public PostMatchInvHandler() {
        Bukkit.getPluginManager().registerEvents(new PostMatchInvGeneralListener(), MicetPvP.getInstance());
    }

    public void recordMatch(Match match) {
        if (match.getContext().isTournamentMatch()) return;
        MicetPvP.getInstance().getMatchHistoryService().record(match);
        messagePlayers(match);
    }

    private void messagePlayers(Match match) {
        Map<UUID, Object[]> invMessages = new HashMap<>();

        BaseComponent[] spectatorLine;
        List<UUID> spectatorUuids = new ArrayList<>(match.getSpectators());

        // don't count actual players and players in silent mode.
        spectatorUuids.removeIf(uuid -> {
            Player player = Bukkit.getPlayer(uuid);
            return player == null || player.hasMetadata("ModMode") || match.getPreviousTeam(uuid) != null;
        });

        if (!spectatorUuids.isEmpty()) {
            List<String> spectatorNames = PatchedPlayerUtils.mapToNames(spectatorUuids);
            spectatorNames.sort(String::compareToIgnoreCase);

            String firstFourNames = Joiner.on(", ").join(
                    spectatorNames.subList(
                            0,
                            Math.min(spectatorNames.size(), 4)));

            if (spectatorNames.size() > 4) {
                firstFourNames += " (+" + (spectatorNames.size() - 4) + " more)";
            }

            HoverEvent hover = new HoverEvent(
                    HoverEvent.Action.SHOW_TEXT,
                    spectatorNames.stream()
                            .map(n -> new TextComponent(ChatColor.AQUA + n + '\n'))
                            .toArray(BaseComponent[]::new));

            spectatorLine = new ComponentBuilder("Spectators (" + spectatorNames.size() + "): ").color(ChatColor.AQUA)
                    .append(firstFourNames).color(ChatColor.GRAY).event(hover)
                    .create();
        } else {
            // this is dumb but it lets us make the variable effectively final
            // (and avoid a working variable)
            spectatorLine = null;
        }

        createInvMessages(match, invMessages);

        invMessages.forEach((uuid, lines) -> {
            Player player = Bukkit.getPlayer(uuid);

            if (player == null) {
                return;
            }

            player.sendMessage(ChatColor.AQUA + "Duration : " + ChatColor.WHITE + getDuration(match));
            player.sendMessage(PostMatchInvLang.LINE);
            player.sendMessage(PostMatchInvLang.INVENTORY_HEADER);

            for (Object line : lines) {
                if (line instanceof TextComponent[]) {
                    player.spigot().sendMessage((TextComponent[]) line);
                } else if (line instanceof TextComponent) {
                    player.spigot().sendMessage((TextComponent) line);
                } else if (line instanceof String) {
                    player.sendMessage((String) line);
                }
            }

            if (spectatorLine != null) {
                player.spigot().sendMessage(spectatorLine);
            }

            player.sendMessage(PostMatchInvLang.LINE);
        });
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

    private void createInvMessages(Match match, Map<UUID, Object[]> invMessages) {
        List<MatchTeam> teams = match.getTeams();

        if (teams.size() != 2 || match.getWinner() == null) {
            // Matches without exactly two teams, and draws without a winner,
            // get neutral participant sections instead of winner/loser sections.
            Object[] generic = PostMatchInvLang.genGenericInvs(match.getHistoryId(), teams, match.getPostMatchPlayers());

            writeSpecInvMessages(match, invMessages, generic);
            writeTeamInvMessages(teams, invMessages, generic);
            return;
        }

        MatchTeam winnerTeam = match.getWinner();
        MatchTeam loserTeam = teams.get(0) == winnerTeam ? teams.get(1) : teams.get(0);

        if (winnerTeam.getAllMembers().size() == 1 && loserTeam.getAllMembers().size() == 1) {
            // 1v1 messages
            Object[] generic = PostMatchInvLang.gen1v1PlayerInvs(match.getHistoryId(), winnerTeam.getFirstMember(),
                    loserTeam.getFirstMember(), match.getPostMatchPlayers());

            writeSpecInvMessages(match, invMessages, generic);
            writeTeamInvMessages(teams, invMessages, generic);
        } else {
            // normal 2 team messages
            writeSpecInvMessages(match, invMessages, PostMatchInvLang.genSpectatorInvs(
                    match.getHistoryId(), winnerTeam, loserTeam, match.getPostMatchPlayers()));
            writeTeamInvMessages(winnerTeam, invMessages,
                    PostMatchInvLang.genTeamInvs(match.getHistoryId(), winnerTeam, winnerTeam, loserTeam, match.getPostMatchPlayers()));
            writeTeamInvMessages(loserTeam, invMessages,
                    PostMatchInvLang.genTeamInvs(match.getHistoryId(), loserTeam, winnerTeam, loserTeam, match.getPostMatchPlayers()));
        }
    }

    private void writeTeamInvMessages(Iterable<MatchTeam> teams, Map<UUID, Object[]> messageMap, Object[] messages) {
        for (MatchTeam team : teams) {
            writeTeamInvMessages(team, messageMap, messages);
        }
    }

    private void writeTeamInvMessages(MatchTeam team, Map<UUID, Object[]> messageMap, Object[] messages) {
        for (UUID member : team.getAllMembers()) {
            // The final loser becomes a spectator after MatchEndEvent returns.
            // Match-specific links remain safe for earlier eliminated participants.
            messageMap.put(member, messages);
        }
    }

    private void writeSpecInvMessages(Match match, Map<UUID, Object[]> messageMap, Object[] messages) {
        for (UUID spectator : match.getSpectators()) {
            messageMap.put(spectator, messages);
        }
    }

}
