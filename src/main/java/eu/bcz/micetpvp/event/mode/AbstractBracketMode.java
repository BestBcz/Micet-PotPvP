package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventCountdown;
import eu.bcz.micetpvp.event.EventNotifier;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.scoreboard.ScoreboardHelper;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shared sequential 1v1 / 2v2 bracket ring engine used independently by SumoMode and BracketsMode.
 * Eliminates the legacy SumoGameEventLogic / BracketsGameEventLogic entanglement.
 */
public abstract class AbstractBracketMode extends AbstractTeamEventMode {

    protected EventTeam currentFighter;
    protected EventTeam currentOpponent;

    @Override
    public void onStart(EventSession session) {
        buildTeams(session, false);
        startNextFight(session);
    }

    protected abstract void applyFightKit(EventSession session, Player player);

    protected void startNextFight(EventSession session) {
        if (session.getState() == EventState.ENDED) {
            return;
        }
        currentFighter = getNextParticipant(null);
        currentOpponent = getNextParticipant(currentFighter);

        if (currentFighter == null || currentOpponent == null || currentFighter == currentOpponent) {
            if (currentFighter != null) {
                EventNotifier.broadcastGlobalOrSession(session, "event.event-winner",
                        currentFighter.getDisplayName(), session.getType().getId());
            }
            session.end();
            return;
        }

        if (currentFighter.getRound() != currentOpponent.getRound()) {
            int maxRound = Math.max(currentFighter.getRound(), currentOpponent.getRound());
            currentFighter.setRound(maxRound);
            currentOpponent.setRound(maxRound);
        }

        currentFighter.resetRoundState();
        currentOpponent.resetRoundState();
        currentFighter.setStarting(true);
        currentOpponent.setStarting(true);

        session.sendLocalized("event.bracket-matchup",
                currentFighter.getDisplayName(), currentOpponent.getDisplayName());

        teleportAndEquipTeam(session, currentFighter, session.getFirstSpawnLocations());
        teleportAndEquipTeam(session, currentOpponent, session.getSecondSpawnLocations());

        EventTeam fighterRef = currentFighter;
        EventTeam opponentRef = currentOpponent;

        if (session.getManager().getPlugin() != null) {
            EventCountdown.start(session.getManager().getPlugin(), session, 5, seconds -> {
                notifyFightersCountdown(fighterRef, opponentRef, seconds);
            }, () -> {
                if (session.getState() != EventState.RUNNING
                        || currentFighter != fighterRef
                        || currentOpponent != opponentRef) {
                    return;
                }
                fighterRef.setStarting(false);
                fighterRef.setFighting(true);
                opponentRef.setStarting(false);
                opponentRef.setFighting(true);
                notifyFightersStarted(fighterRef, opponentRef);
            });
        } else {
            fighterRef.setStarting(false);
            fighterRef.setFighting(true);
            opponentRef.setStarting(false);
            opponentRef.setFighting(true);
        }
    }

    private void teleportAndEquipTeam(EventSession session, EventTeam team, Location[] spawns) {
        int index = 0;
        for (UUID uuid : team.getMembers()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) {
                team.markEliminated(uuid);
                continue;
            }
            player.getInventory().clear();
            player.getInventory().setArmorContents(null);
            player.setSprinting(false);
            player.setVelocity(new Vector(0, 0, 0));
            player.setHealth(player.getMaxHealth());
            player.setFoodLevel(20);
            player.setFireTicks(0);
            player.setFallDistance(0F);
            if (spawns != null && spawns.length > 0) {
                player.teleport(spawns[Math.min(index, spawns.length - 1)]);
            }
            applyFightKit(session, player);
            player.updateInventory();
            session.refreshVisualsFor(player);
            index++;
        }
    }

    private void notifyFightersCountdown(EventTeam a, EventTeam b, int seconds) {
        for (Player player : a.getOnlinePlayers()) {
            MenuText.send(player, "event.round-countdown", seconds);
            player.playSound(player.getLocation(), Sound.NOTE_PLING, 1F, 1F);
        }
        for (Player player : b.getOnlinePlayers()) {
            MenuText.send(player, "event.round-countdown", seconds);
            player.playSound(player.getLocation(), Sound.NOTE_PLING, 1F, 1F);
        }
    }

    private void notifyFightersStarted(EventTeam a, EventTeam b) {
        for (Player player : a.getOnlinePlayers()) {
            MenuText.send(player, "event.round-started");
            player.playSound(player.getLocation(), Sound.NOTE_PLING, 1F, 2F);
        }
        for (Player player : b.getOnlinePlayers()) {
            MenuText.send(player, "event.round-started");
            player.playSound(player.getLocation(), Sound.NOTE_PLING, 1F, 2F);
        }
    }

    protected void checkRoundOutcome(EventSession session) {
        if (session.getState() != EventState.RUNNING) {
            return;
        }
        EventTeam winner = findWinningTeam();
        EventTeam loser = findLosingTeam();
        if (winner == null || loser == null) {
            return;
        }

        winner.resetRoundState();
        winner.incrementRound();
        teams.remove(loser);
        currentFighter = null;
        currentOpponent = null;

        for (Player player : winner.getOnlinePlayers()) {
            session.resetToEventLobby(player);
        }
        for (Player player : loser.getOnlinePlayers()) {
            session.moveToSpectator(player, false);
        }

        if (getNextParticipant(winner) == null) {
            EventNotifier.broadcastGlobalOrSession(session, "event.event-winner",
                    winner.getDisplayName(), session.getType().getId());
            session.end();
        } else {
            session.sendLocalized("event.bracket-beat", winner.getDisplayName(), loser.getDisplayName());
            startNextFight(session);
        }
    }

    private EventTeam findWinningTeam() {
        for (EventTeam team : teams) {
            if ((team.isFighting() || team.isStarting()) && !team.isFinished()) {
                return team;
            }
        }
        return null;
    }

    private EventTeam findLosingTeam() {
        for (EventTeam team : teams) {
            if ((team.isFighting() || team.isStarting()) && team.isFinished()) {
                return team;
            }
        }
        return null;
    }

    public EventTeam getNextParticipant(EventTeam exclude) {
        EventTeam best = null;
        for (EventTeam team : teams) {
            if (team == exclude) {
                continue;
            }
            if (best == null || team.getRound() < best.getRound()) {
                best = team;
            }
        }
        return best;
    }

    public int getDisplayRound() {
        EventTeam next = getNextParticipant(null);
        return 1 + (next == null ? 0 : next.getRound());
    }

    @Override
    public void onMove(EventSession session, PlayerMoveEvent event) {
        EventTeam team = getTeam(event.getPlayer().getUniqueId());
        if (team != null && team.isStarting()) {
            if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                    || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
                event.getPlayer().teleport(event.getFrom());
                event.getPlayer().setVelocity(new Vector(0, -1, 0));
            }
        }
    }

    @Override
    public void onParticipantLeave(EventSession session, UUID playerId, boolean disconnected) {
        invites.remove(playerId);
        invites.values().removeIf(playerId::equals);

        EventTeam team = getTeam(playerId);
        if (team == null) {
            return;
        }
        if (session.getState() == EventState.RECRUITING || session.getState() == EventState.PAIRING) {
            teams.remove(team);
            return;
        }
        if (team.isFighting() || team.isStarting()) {
            team.markEliminated(playerId);
            if (team.isFinished()) {
                checkRoundOutcome(session);
            }
        } else {
            team.removeMember(playerId);
            if (team.isEmpty()) {
                teams.remove(team);
                if (teams.size() == 1 && currentFighter == null) {
                    EventTeam last = teams.iterator().next();
                    EventNotifier.broadcastGlobalOrSession(session, "event.event-winner",
                            last.getDisplayName(), session.getType().getId());
                    session.end();
                } else if (teams.isEmpty()) {
                    session.end();
                }
            }
        }
    }

    @Override
    public List<String> getScoreboardLines(EventSession session, Player viewer) {
        List<String> lines = new ArrayList<>();
        String eventName = EventMenuText.name(viewer, getType());
        if (session.getOptions().isDuos()) {
            eventName = "2v2 " + eventName;
        }
        ScoreboardHelper.addSeparator(lines);
        lines.add(MenuText.text(viewer, "event.sb-event", eventName));
        lines.add(MenuText.text(viewer, "event.sb-players",
                getPlayersLeft(session), session.getAllMembers().size()));

        if (session.getState() == EventState.RUNNING) {
            lines.add(MenuText.text(viewer, "event.sb-round", getDisplayRound()));
            if (!session.getOptions().isDuos() && currentFighter != null && currentOpponent != null) {
                lines.add(MenuText.text(viewer, "event.sb-fight",
                        currentFighter.getDisplayName(), currentOpponent.getDisplayName()));
            }
        }
        lines.add("");
        lines.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(lines);
        return lines;
    }

    @Override
    public void onEnd(EventSession session) {
        currentFighter = null;
        currentOpponent = null;
        super.onEnd(session);
    }
}
