package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.util.hologram.HologramService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Keep a long sneak from hiding a CaveUHC player behind blocks. */
public final class CaveUhcSneakListener implements Listener {
    private static final int GRACE_TICKS = 20;
    private static final double NAME_HEIGHT = 2.35D;
    private final Map<UUID, Participant> players = new HashMap<>();
    private BukkitTask task;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStart(MatchStartEvent event) {
        Match match = event.getMatch();
        if (!"CAVEUHC".equalsIgnoreCase(match.getKitType().getId())) return;

        for (var team : match.getTeams()) {
            for (UUID id : team.getAliveMembers()) {
                Player player = Bukkit.getPlayer(id);
                if (player == null) continue;
                Participant previous = players.put(id, new Participant(match, player));
                if (previous != null) previous.reset();
            }
        }
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(MicetPvP.getInstance(), this::tick, 1L, 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToggle(PlayerToggleSneakEvent event) {
        // A release and a new press can both arrive between two server ticks.
        if (event.isSneaking()) return;
        Participant participant = players.get(event.getPlayer().getUniqueId());
        if (participant != null) participant.reset();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEnd(MatchEndEvent event) {
        players.values().removeIf(p -> {
            if (p.match != event.getMatch()) return false;
            p.reset();
            return true;
        });
    }

    private void tick() {
        players.values().removeIf(p -> !p.update());
        if (players.isEmpty()) {
            task.cancel();
            task = null;
        }
    }

    private static final class Participant {
        private final Match match;
        private final Player player;
        private final World world;
        private int sneakTicks;
        private HologramService.Display label;

        Participant(Match match, Player player) {
            this.match = match;
            this.player = player;
            this.world = player.getWorld();
        }

        boolean update() {
            MicetPvP plugin = MicetPvP.getInstance();
            var matches = plugin.getMatchHandler();
            if (match.getState() != MatchState.IN_PROGRESS || !player.isOnline() || player.isDead()
                    || matches.getMatchPlaying(player) != match || match.isSpectator(player.getUniqueId())
                    || player.getWorld() != world) {
                reset();
                return false;
            }
            if (!player.isSneaking()) {
                reset();
                return true;
            }
            if (++sneakTicks <= GRACE_TICKS) return true;

            Location top = player.getLocation().add(0, NAME_HEIGHT, 0);
            top.setYaw(0);
            top.setPitch(0);
            String name = player.getDisguisedName();
            if (label == null) {
                label = plugin.getHologramService().create(top, List.of(name),
                        viewer -> viewer != player && matches.getMatchPlayingOrSpectating(viewer) == match
                                && viewer.canSee(player));
            } else {
                label.teleport(top);
                label.setLine(0, name);
            }
            return true;
        }

        void reset() {
            sneakTicks = 0;
            if (label != null) {
                label.delete();
                label = null;
            }
        }
    }
}
