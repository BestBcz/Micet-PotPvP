package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.event.EventCountdown;
import eu.bcz.micetpvp.event.EventNotifier;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.locale.EventMenuText;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.scoreboard.ScoreboardHelper;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Shared multi-spawn last-team-standing engine for LmsMode and SkywarsMode.
 * Tracks kills in memory (never mutates vanilla Statistic.PLAYER_KILLS) and guards eventSpawns bounds.
 */
public abstract class AbstractSurvivalMode extends AbstractTeamEventMode {

    protected final Map<UUID, Integer> playerKills = new HashMap<>();

    @Override
    public int getMaxPlayers(EventSession session) {
        Arena arena = session.getArena();
        if (arena == null || arena.getEventSpawns() == null || arena.getEventSpawns().isEmpty()) {
            return -1;
        }
        return arena.getEventSpawns().size() * session.getOptions().getTeamSize();
    }

    @Override
    public void onStart(EventSession session) {
        buildTeams(session, true);
        playerKills.clear();

        Arena arena = session.getArena();
        List<Location> spawns = arena == null ? null : arena.getEventSpawns();
        if (spawns == null || spawns.isEmpty()) {
            session.sendLocalized("event.no-arena-available", session.getType().getId());
            session.end();
            return;
        }

        int index = 0;
        for (EventTeam team : teams) {
            team.setStarting(true);
            team.setFighting(false);
            Location spawn = spawns.get(index % spawns.size());
            index++;
            for (Player player : team.getOnlinePlayers()) {
                player.getInventory().clear();
                player.getInventory().setArmorContents(null);
                player.setHealth(player.getMaxHealth());
                player.setFoodLevel(20);
                player.teleport(spawn);
                player.updateInventory();
            }
        }

        if (session.getManager().getPlugin() != null) {
            EventCountdown.start(session.getManager().getPlugin(), session, 5, seconds -> {
                for (EventTeam team : teams) {
                    for (Player player : team.getOnlinePlayers()) {
                        MenuText.send(player, "event.round-countdown", seconds);
                        player.playSound(player.getLocation(), Sound.NOTE_PLING, 1F, 1F);
                    }
                }
            }, () -> {
                if (session.getState() != EventState.RUNNING) {
                    return;
                }
                for (EventTeam team : teams) {
                    team.setStarting(false);
                    team.setFighting(true);
                    for (Player player : team.getOnlinePlayers()) {
                        MenuText.send(player, "event.round-started");
                        player.playSound(player.getLocation(), Sound.NOTE_PLING, 1F, 2F);
                    }
                }
                onSurvivalCombatBegin(session);
            });
        } else {
            for (EventTeam team : teams) {
                team.setStarting(false);
                team.setFighting(true);
            }
            onSurvivalCombatBegin(session);
        }
    }

    protected void onSurvivalCombatBegin(EventSession session) {
    }

    protected void filterDeathDrops(EventSession session, PlayerDeathEvent event) {
    }

    protected boolean healKillerOnKill() {
        return false;
    }

    protected void checkSurvivalOutcome(EventSession session) {
        if (session.getState() != EventState.RUNNING) {
            return;
        }
        List<EventTeam> alive = new ArrayList<>();
        for (EventTeam team : teams) {
            if (!team.isFinished() && team.hasAnyOnlineMember()) {
                alive.add(team);
            }
        }
        if (alive.size() == 1) {
            EventTeam winner = alive.get(0);
            EventNotifier.broadcastGlobalOrSession(session, "event.event-winner",
                    winner.getDisplayName(), session.getType().getId());
            session.end();
        } else if (alive.isEmpty()) {
            session.end();
        }
    }

    public int getKills(UUID playerId) {
        return playerKills.getOrDefault(playerId, 0);
    }

    @Override
    public void onMove(EventSession session, PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (session.isSpectator(player.getUniqueId()) && event.getTo().getBlockY() <= 0) {
            Location spec = session.resolveSpectatorLocation();
            if (spec != null) {
                player.teleport(spec);
            }
            return;
        }
        EventTeam team = getTeam(player.getUniqueId());
        if (team != null && team.isStarting()) {
            if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                    || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
                player.teleport(event.getFrom());
                player.setVelocity(new Vector(0, -1, 0));
            }
        }
    }

    @Override
    public void onDamage(EventSession session, EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        if (session.isSpectator(victim.getUniqueId()) || session.getState() != EventState.RUNNING) {
            event.setCancelled(true);
            return;
        }
        EventTeam team = getTeam(victim.getUniqueId());
        if (team == null || team.isStarting() || !team.isFighting() || team.isEliminated(victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @Override
    public void onDamageByEntity(EventSession session, EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        if (session.isSpectator(victim.getUniqueId()) || session.getState() != EventState.RUNNING) {
            event.setCancelled(true);
            return;
        }
        EventTeam victimTeam = getTeam(victim.getUniqueId());
        Player damager = PlayerUtils.getDamageSource(event.getDamager());
        if (victimTeam == null || !victimTeam.isFighting() || victimTeam.isEliminated(victim.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (damager != null) {
            if (session.isSpectator(damager.getUniqueId()) || victimTeam.contains(damager.getUniqueId())) {
                event.setCancelled(true);
                return;
            }
            EventTeam damagerTeam = getTeam(damager.getUniqueId());
            if (damagerTeam == null || !damagerTeam.isFighting() || damagerTeam.isEliminated(damager.getUniqueId())) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(false);
        }
    }

    @Override
    public void onDeath(EventSession session, PlayerDeathEvent event) {
        Player victim = event.getEntity();
        EventTeam team = getTeam(victim.getUniqueId());
        if (team == null) {
            return;
        }

        Location deathLoc = victim.getLocation();
        if (deathLoc.getBlockY() < 0) {
            deathLoc = session.resolveSpectatorLocation();
        }
        filterDeathDrops(session, event);

        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim) && session.isParticipant(killer.getUniqueId())) {
            playerKills.put(killer.getUniqueId(), getKills(killer.getUniqueId()) + 1);
            EventTeam killerTeam = getTeam(killer.getUniqueId());
            if (killerTeam != null) {
                killerTeam.incrementKills();
            }
            if (healKillerOnKill()) {
                killer.setHealth(killer.getMaxHealth());
            }
            session.sendLocalized("event.player-killed", victim.getName(), killer.getName());
        } else {
            session.sendLocalized("event.player-died", victim.getName());
        }

        team.markEliminated(victim.getUniqueId());

        final Location respawnTarget = deathLoc;
        if (session.getManager().getPlugin() != null) {
            session.trackTask(Bukkit.getScheduler().runTaskLater(session.getManager().getPlugin(), () -> {
                if (victim.isOnline() && session.getState() != EventState.ENDED) {
                    victim.spigot().respawn();
                    session.moveToSpectator(victim, false);
                    if (respawnTarget != null) {
                        victim.teleport(respawnTarget);
                    }
                }
                checkSurvivalOutcome(session);
            }, 2L));
        } else {
            checkSurvivalOutcome(session);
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
        team.markEliminated(playerId);
        checkSurvivalOutcome(session);
    }

    @Override
    public List<String> getScoreboardLines(EventSession session, Player viewer) {
        List<String> lines = new ArrayList<>();
        String eventName = EventMenuText.name(viewer, getType());
        if (session.getOptions().isDuos()) {
            eventName = "2v2 " + eventName;
        }
        int denom = getMaxPlayers(session) > 0 ? getMaxPlayers(session) : session.getAllMembers().size();
        ScoreboardHelper.addSeparator(lines);
        lines.add(MenuText.text(viewer, "event.sb-event", eventName));
        lines.add(MenuText.text(viewer, "event.sb-players", getPlayersLeft(session), denom));
        if (session.getState() == EventState.RUNNING) {
            lines.add(MenuText.text(viewer, "event.sb-kills", getKills(viewer.getUniqueId())));
        }
        lines.add("");
        lines.add(ScoreboardHelper.FOOTER);
        ScoreboardHelper.addSeparatorLong(lines);
        return lines;
    }

    @Override
    public void onEnd(EventSession session) {
        playerKills.clear();
        super.onEnd(session);
    }
}
