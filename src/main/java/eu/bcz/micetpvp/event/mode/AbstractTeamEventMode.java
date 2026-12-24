package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventMode;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.locale.MenuText;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shared base for team-based arena Event modes (Sumo, Brackets, LMS, Skywars).
 * Manages 1v1/2v2 team formation, right-click duo invites, and team nametag colors.
 */
public abstract class AbstractTeamEventMode implements EventMode {

    protected final Set<EventTeam> teams = new LinkedHashSet<>();
    protected final Map<UUID, UUID> invites = new HashMap<>();

    protected void buildTeams(EventSession session, boolean allowOddSolo) {
        Set<UUID> participants = session.getParticipants();
        if (session.getOptions().isDuos()) {
            // Keep valid pre-paired duo teams where both players are still participants.
            teams.removeIf(team -> {
                for (UUID member : team.getMembers()) {
                    if (!participants.contains(member)) {
                        return true;
                    }
                }
                return team.size() < 2;
            });

            List<UUID> unpaired = new ArrayList<>();
            for (UUID uuid : participants) {
                if (!containsTeamMember(uuid)) {
                    unpaired.add(uuid);
                }
            }
            Collections.shuffle(unpaired);

            int i = 0;
            while (i + 1 < unpaired.size()) {
                UUID first = unpaired.get(i++);
                UUID second = unpaired.get(i++);
                EventTeam team = new EventTeam(first, second);
                teams.add(team);
                Player p1 = Bukkit.getPlayer(first);
                Player p2 = Bukkit.getPlayer(second);
                if (p1 != null && p2 != null) {
                    MenuText.send(p1, "event.team-auto-paired", p2.getName());
                    MenuText.send(p2, "event.team-auto-paired", p1.getName());
                }
            }
            if (i < unpaired.size()) {
                UUID odd = unpaired.get(i);
                if (allowOddSolo) {
                    teams.add(new EventTeam(odd));
                } else {
                    Player oddPlayer = Bukkit.getPlayer(odd);
                    if (oddPlayer != null && oddPlayer.isOnline()) {
                        MenuText.send(oddPlayer, "event.team-no-partner");
                        session.moveToSpectator(oddPlayer, false);
                    }
                }
            }
        } else {
            teams.clear();
            for (UUID uuid : participants) {
                teams.add(new EventTeam(uuid));
            }
        }
        invites.clear();
    }

    public Set<EventTeam> getTeams() {
        return Collections.unmodifiableSet(teams);
    }

    public void addTeam(EventTeam team) {
        if (team != null) {
            teams.add(team);
        }
    }

    public EventTeam getTeam(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (EventTeam team : teams) {
            if (team.contains(uuid)) {
                return team;
            }
        }
        return null;
    }

    public boolean containsTeamMember(UUID uuid) {
        return getTeam(uuid) != null;
    }

    public int getPlayersLeft(EventSession session) {
        if (session.getState() == EventState.RECRUITING || session.getState() == EventState.PAIRING) {
            return session.getParticipants().size();
        }
        int left = 0;
        for (EventTeam team : teams) {
            left += team.getAliveMembers().size();
        }
        return left;
    }

    @Override
    public void onInteractEntity(EventSession session, PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Player)) {
            return;
        }
        if (!session.getOptions().isDuos()) {
            return;
        }
        if (session.getState() != EventState.RECRUITING && session.getState() != EventState.PAIRING) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getItemInHand() != null && player.getItemInHand().getType() != Material.AIR) {
            return;
        }
        Player clicked = (Player) event.getRightClicked();
        UUID playerId = player.getUniqueId();
        UUID clickedId = clicked.getUniqueId();
        if (!session.isParticipant(playerId) || !session.isParticipant(clickedId)) {
            return;
        }
        if (containsTeamMember(playerId)) {
            MenuText.send(player, "event.team-already-in");
            return;
        }
        if (containsTeamMember(clickedId)) {
            MenuText.send(player, "event.team-target-already-in", clicked.getName());
            return;
        }
        if (clickedId.equals(invites.get(playerId))) {
            MenuText.send(player, "event.team-invite-already-sent", clicked.getName());
            return;
        }
        if (playerId.equals(invites.get(clickedId))) {
            invites.remove(playerId);
            invites.remove(clickedId);
            teams.add(new EventTeam(playerId, clickedId));
            MenuText.send(player, "event.team-joined", clicked.getName());
            MenuText.send(clicked, "event.team-joined", player.getName());
            session.refreshVisualsFor(player);
            session.refreshVisualsFor(clicked);
            return;
        }
        invites.put(playerId, clickedId);
        MenuText.send(player, "event.team-invite-sent", clicked.getName());
        MenuText.send(clicked, "event.team-invite-received", player.getName());
        session.refreshVisualsFor(player);
        session.refreshVisualsFor(clicked);
    }

    @Override
    public String getNameTagColor(EventSession session, Player target, Player viewer) {
        if (target == null || viewer == null) {
            return ChatColor.RED.toString();
        }
        UUID targetId = target.getUniqueId();
        UUID viewerId = viewer.getUniqueId();
        if (session.isSpectator(targetId)) {
            return ChatColor.GRAY.toString();
        }
        if (viewerId.equals(invites.get(targetId)) || targetId.equals(invites.get(viewerId))) {
            return ChatColor.YELLOW.toString();
        }
        EventTeam team = getTeam(targetId);
        if (team != null && team.contains(viewerId)) {
            return ChatColor.GREEN.toString();
        }
        if (team == null && session.getState() == EventState.RUNNING) {
            return ChatColor.GRAY.toString();
        }
        return ChatColor.RED.toString();
    }

    @Override
    public void onEnd(EventSession session) {
        teams.clear();
        invites.clear();
    }
}
