package eu.bcz.micetpvp.event;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Pure UUID-backed team representation shared across all Event modes and Tournament.
 * Decouples 1v1 tournaments and party-internal events from requiring separate Party instances.
 */
public final class EventTeam {

    private final UUID teamId = UUID.randomUUID();
    private final UUID sourcePartyId;
    private final Set<UUID> members = new LinkedHashSet<>();
    private final Set<UUID> eliminated = new HashSet<>();

    private int round;
    private int kills;
    private int byeCount;
    private int lastByeRound = -1;
    private boolean fighting;
    private boolean starting;

    public EventTeam(UUID... members) {
        this(null, java.util.Arrays.asList(members));
    }

    public EventTeam(Collection<UUID> members) {
        this(null, members);
    }

    public EventTeam(UUID sourcePartyId, Collection<UUID> members) {
        this.sourcePartyId = sourcePartyId;
        if (members != null) {
            this.members.addAll(members);
        }
    }

    public UUID getTeamId() {
        return teamId;
    }

    public UUID getSourcePartyId() {
        return sourcePartyId;
    }

    public Set<UUID> getMembers() {
        return Collections.unmodifiableSet(members);
    }

    public boolean contains(UUID uuid) {
        return uuid != null && members.contains(uuid);
    }

    public boolean removeMember(UUID uuid) {
        eliminated.remove(uuid);
        return members.remove(uuid);
    }

    public int size() {
        return members.size();
    }

    public boolean isEmpty() {
        return members.isEmpty();
    }

    public UUID getLeader() {
        return members.isEmpty() ? null : members.iterator().next();
    }

    public void markEliminated(UUID uuid) {
        if (uuid != null && members.contains(uuid)) {
            eliminated.add(uuid);
        }
    }

    public boolean isEliminated(UUID uuid) {
        return uuid != null && eliminated.contains(uuid);
    }

    public boolean isFinished() {
        return members.isEmpty() || eliminated.size() >= members.size();
    }

    public List<UUID> getAliveMembers() {
        List<UUID> alive = new ArrayList<>();
        for (UUID member : members) {
            if (!eliminated.contains(member)) {
                alive.add(member);
            }
        }
        return alive;
    }

    public List<Player> getOnlinePlayers() {
        List<Player> online = new ArrayList<>();
        for (UUID member : members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null && player.isOnline()) {
                online.add(player);
            }
        }
        return online;
    }

    public boolean hasAnyOnlineMember() {
        for (UUID member : members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null && player.isOnline()) {
                return true;
            }
        }
        return false;
    }

    public void resetRoundState() {
        eliminated.clear();
        fighting = false;
        starting = false;
    }

    public int getRound() {
        return round;
    }

    public void setRound(int round) {
        this.round = round;
    }

    public void incrementRound() {
        this.round++;
    }

    public int getKills() {
        return kills;
    }

    public void incrementKills() {
        this.kills++;
    }

    public int getByeCount() {
        return byeCount;
    }

    public int getLastByeRound() {
        return lastByeRound;
    }

    public void recordBye(int currentRound) {
        this.byeCount++;
        this.lastByeRound = currentRound;
    }

    public boolean isFighting() {
        return fighting;
    }

    public void setFighting(boolean fighting) {
        this.fighting = fighting;
    }

    public boolean isStarting() {
        return starting;
    }

    public void setStarting(boolean starting) {
        this.starting = starting;
    }

    public String getDisplayName() {
        if (members.isEmpty()) {
            return "Empty Team";
        }
        if (members.size() <= 2) {
            List<String> names = new ArrayList<>(members.size());
            for (UUID member : members) {
                names.add(resolveName(member));
            }
            return String.join(ChatColor.YELLOW + " + " + ChatColor.WHITE, names);
        }
        return resolveName(getLeader()) + "'s Team";
    }

    public static String resolveName(UUID uuid) {
        if (uuid == null) {
            return "Unknown";
        }
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        MicetPvP plugin = MicetPvP.getInstance();
        if (plugin != null && plugin.getUuidCache() != null) {
            String cached = plugin.getUuidCache().name(uuid);
            if (cached != null) {
                return cached;
            }
        }
        return uuid.toString().substring(0, 8);
    }
}
