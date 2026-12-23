package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.BoxingRules;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchSpectatorJoinEvent;
import eu.bcz.micetpvp.match.event.MatchSpectatorLeaveEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import net.minecraft.server.v1_7_R4.PacketPlayOutScoreboardScore;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerHealthChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Handles registering and un-registering the Objective that shows the health
 * below player's name-tags. This is also responsible for listening to health
 * changes and sending the update score packets manually, for consistency.
 */
public final class MatchHealthDisplayListener implements Listener {

    private static final String OBJECTIVE_NAME = "HealthDisplay";
    private static MatchHealthDisplayListener instance;
    private final Map<UUID, Match> objectiveOwners = new HashMap<>();

    public MatchHealthDisplayListener() {
        instance = this;
    }

    public static void refreshMatch(Match match) {
        if (instance != null && match != null) {
            instance.refreshMatchDisplay(match);
        }
    }

    @EventHandler
    public void onMatchCountdownStart(MatchStartEvent event) {
        Match match = event.getMatch();

        if (!usesHealthDisplay(match)) {
            return;
        }

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            if (match.getState() != MatchState.IN_PROGRESS) {
                return;
            }

            // initialize the objective for all of the recipients (players + spectators)
            for (Player player : getRecipients(match)) {
                initialize(player, match);
            }

            // send the health of the players in the match to all of the recipients
            for (Player player : getPlayers(match)) {
                sendToAll(player, match);
            }
        }, 1L);
    }

    @EventHandler
    public void onMatchTerminate(MatchTerminateEvent event) {
        Match match = event.getMatch();

        if (!usesHealthDisplay(match)) {
            return;
        }

        // Only clear objectives that are still owned by this match. A rematch may
        // already have taken ownership before this delayed terminate event arrives.
        clearAllOwnedBy(match);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (!matchHandler.isPlayingMatch(player)) {
            return;
        }

        Match match = matchHandler.getMatchPlaying(player);

        // remove the dead player's scores
        if (usesHealthDisplay(match)) {
            for (Player viewer : getRecipients(match)) {
                clear(viewer, player);
            }
        }
    }

    @EventHandler
    public void onSpectatorJoin(MatchSpectatorJoinEvent event) {
        Match match = event.getMatch();

        if (!usesHealthDisplay(match)) {
            return;
        }

        // initialize the objective and send everyone's health to the spectator who joined
        initialize(event.getSpectator(), match);
        sendAllTo(event.getSpectator(), match);
    }

    @EventHandler
    public void onSpectatorLeave(MatchSpectatorLeaveEvent event) {
        if (!usesHealthDisplay(event.getMatch())) {
            return;
        }

        // clear the spectator's health display objective
        clearAll(event.getSpectator(), event.getMatch());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Match owner = objectiveOwners.get(player.getUniqueId());

        if (owner != null) {
            clearAll(player, owner);
        }
    }

    @EventHandler
    public void onHealthChange(PlayerHealthChangeEvent event) {
        Player player = event.getPlayer();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (!matchHandler.isPlayingMatch(player)) {
            return;
        }

        Match match = matchHandler.getMatchPlaying(player);

        // send the health change to everyone
        if (usesHealthDisplay(match)) {
            sendToAll(player, match);
        }
    }

    void refreshBoxingDisplay(Player player, Match match) {
        if (BoxingRules.isBoxing(match)) {
            sendToAll(player, match);
        }
    }

    void refreshMatchDisplay(Match match) {
        if (!usesHealthDisplay(match)) {
            return;
        }
        for (Player target : getPlayers(match)) {
            sendToAll(target, match);
        }
    }

    private void sendAllTo(Player viewer, Match match) {
        Objective objective = viewer.getScoreboard().getObjective(OBJECTIVE_NAME);

        if (objective == null || objectiveOwners.get(viewer.getUniqueId()) != match) {
            return; // not initialized
        }

        for (Player target : getPlayers(match)) {
            try {
                PacketPlayOutScoreboardScore packet = new PacketPlayOutScoreboardScore();
                aField.set(packet, target.getDisguisedName());
                bField.set(packet, OBJECTIVE_NAME);
                cField.set(packet, getDisplayScore(target, match));
                dField.set(packet, 0);

                ((CraftPlayer) viewer).getHandle().playerConnection.sendPacket(packet);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void sendToAll(Player target, Match match) {
        try {
            PacketPlayOutScoreboardScore packet = new PacketPlayOutScoreboardScore();
            aField.set(packet, target.getDisguisedName());
            bField.set(packet, OBJECTIVE_NAME);
            cField.set(packet, getDisplayScore(target, match));
            dField.set(packet, 0);

            for (Player viewer : getRecipients(match)) {
                if (objectiveOwners.get(viewer.getUniqueId()) != match) {
                    continue;
                }
                ((CraftPlayer) viewer).getHandle().playerConnection.sendPacket(packet);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void initialize(Player player, Match match) {
        if (player == null || !player.isOnline()) {
            return;
        }

        Scoreboard scoreboard = player.getScoreboard();
        Objective objective = scoreboard.getObjective(OBJECTIVE_NAME);

        if (objective == null) {
            objective = scoreboard.registerNewObjective(OBJECTIVE_NAME, "dummy");
        }

        objective.setDisplayName(ChatColor.DARK_RED + "❤");
        objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
        objectiveOwners.put(player.getUniqueId(), match);
    }

    private void clearAllOwnedBy(Match match) {
        List<UUID> ownedPlayers = new ArrayList<>();

        for (Map.Entry<UUID, Match> entry : objectiveOwners.entrySet()) {
            if (entry.getValue() == match) {
                ownedPlayers.add(entry.getKey());
            }
        }

        for (UUID playerUuid : ownedPlayers) {
            Player player = Bukkit.getPlayer(playerUuid);

            if (player == null || !player.isOnline()) {
                objectiveOwners.remove(playerUuid, match);
                continue;
            }

            clearAll(player, match);
        }
    }

    private void clearAll(Player player, Match match) {
        if (player == null || !objectiveOwners.remove(player.getUniqueId(), match)) {
            return;
        }

        Scoreboard scoreboard = player.getScoreboard();
        if (isScoreboardStillInUse(scoreboard)) {
            return;
        }

        // Do not unregister an unrelated objective that another plugin placed in
        // the BELOW_NAME slot.
        Objective objective = scoreboard.getObjective(OBJECTIVE_NAME);
        if (objective != null) {
            objective.unregister();
        }
    }

    private boolean isScoreboardStillInUse(Scoreboard scoreboard) {
        for (UUID playerUuid : objectiveOwners.keySet()) {
            Player owner = Bukkit.getPlayer(playerUuid);

            if (owner != null && owner.isOnline() && owner.getScoreboard() == scoreboard) {
                return true;
            }
        }

        return false;
    }

    private void clear(Player viewer, Player target) {
        viewer.getScoreboard().resetScores(target.getDisguisedName());
    }

    private List<Player> getRecipients(Match match) {
        List<Player> recipients = new ArrayList<>();
        recipients.addAll(getPlayers(match));

        for (UUID spectatorUuid : match.getSpectators()) {
            addOnlinePlayer(recipients, spectatorUuid);
        }

        return recipients;
    }

    private List<Player> getPlayers(Match match) {
        List<Player> players = new ArrayList<>();

        for (MatchTeam team : match.getTeams()) {
            for (UUID playerUuid : team.getAliveMembers()) {
                addOnlinePlayer(players, playerUuid);
            }
        }

        return players;
    }

    private void addOnlinePlayer(List<Player> players, UUID playerUuid) {
        Player player = Bukkit.getPlayer(playerUuid);

        if (player != null && player.isOnline()) {
            players.add(player);
        }
    }

    private int getHealth(Player player) {
        return (int) Math.ceil(player.getHealth() + ((CraftPlayer) player).getHandle().getAbsorptionHearts());
    }

    private int getDisplayScore(Player player, Match match) {
        if (BoxingRules.isBoxing(match)) {
            return BoxingRules.getHitsRemaining(match, player.getUniqueId());
        }
        if (match.getBlockFightData() != null) {
            return match.getBlockFightData().getHitsRemaining(player.getUniqueId());
        }

        return getHealth(player);
    }

    private boolean usesHealthDisplay(Match match) {
        return BoxingRules.isBoxing(match) || match.getBlockFightData() != null || match.getKitType().isHealthShown();
    }

    private static Field aField = null;
    private static Field bField = null;
    private static Field cField = null;
    private static Field dField = null;

    static {
        try {
            aField = PacketPlayOutScoreboardScore.class.getDeclaredField("a");
            aField.setAccessible(true);

            bField = PacketPlayOutScoreboardScore.class.getDeclaredField("b");
            bField.setAccessible(true);

            cField = PacketPlayOutScoreboardScore.class.getDeclaredField("c");
            cField.setAccessible(true);

            dField = PacketPlayOutScoreboardScore.class.getDeclaredField("d");
            dField.setAccessible(true);
        } catch (NoSuchFieldException e) {
            e.printStackTrace();
        }
    }

}
