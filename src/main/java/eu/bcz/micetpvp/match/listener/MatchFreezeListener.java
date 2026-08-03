package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.freeze.PlayerFreezeHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.event.MatchCountdownStartEvent;
import eu.bcz.micetpvp.match.event.MatchEndEvent;
import eu.bcz.micetpvp.match.event.MatchStartEvent;
import eu.bcz.micetpvp.match.event.MatchTerminateEvent;
import eu.bcz.micetpvp.util.EntitySyncUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public final class MatchFreezeListener implements Listener {

    private final PlayerFreezeHandler freezeHandler;
    private final Map<UUID, Match> freezeOwners = new HashMap<>();

    public MatchFreezeListener(PlayerFreezeHandler freezeHandler) {
        this.freezeHandler = freezeHandler;
    }

    @EventHandler
    public void onCountdownStart(MatchCountdownStartEvent event) {
        Match match = event.getMatch();
        if (!usesStartFreeze(match)) {
            return;
        }

        forEachParticipant(match, true, player -> {
            if (freezeHandler.freeze(player)) {
                freezeOwners.put(player.getUniqueId(), match);
            } else {
                MicetPvP.getInstance().getLogger().warning(
                        "Failed to freeze " + player.getName() + " for " + match.getKitType().getId()
                                + " countdown.");
            }
        });
    }

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        if (usesStartFreeze(event.getMatch())) {
            Match match = event.getMatch();
            Bukkit.getScheduler().runTask(MicetPvP.getInstance(), () -> {
                boolean participantUnfrozen = unfreezeParticipants(match);

                if (participantUnfrozen && isCaveUhc(match)) {
                    Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
                        if (match.getState() == MatchState.IN_PROGRESS) {
                            EntitySyncUtils.repairMatchParticipants(match);
                        }
                    }, 1L);
                }
            });
        }
    }

    @EventHandler
    public void onMatchEnd(MatchEndEvent event) {
        unfreezeParticipants(event.getMatch());
    }

    @EventHandler
    public void onMatchTerminate(MatchTerminateEvent event) {
        unfreezeParticipants(event.getMatch());
    }

    private boolean unfreezeParticipants(Match match) {
        boolean participantUnfrozen = false;

        for (MatchTeam team : match.getTeams()) {
            for (UUID playerUuid : team.getAllMembers()) {
                // End/terminate events from an older match may arrive after a
                // rematch has already frozen the same player. Only the match
                // that owns the current freeze is allowed to remove it.
                if (!freezeOwners.remove(playerUuid, match)) {
                    continue;
                }

                Player player = Bukkit.getPlayer(playerUuid);
                if (player != null && player.isOnline() && freezeHandler.unfreeze(player)) {
                    participantUnfrozen = true;
                }
            }
        }

        return participantUnfrozen;
    }

    private void forEachParticipant(Match match, boolean aliveOnly, Consumer<Player> action) {
        for (MatchTeam team : match.getTeams()) {
            Iterable<UUID> members = aliveOnly ? team.getAliveMembers() : team.getAllMembers();

            for (UUID playerUuid : members) {
                if (match.isSpectator(playerUuid)) {
                    continue;
                }

                Player player = Bukkit.getPlayer(playerUuid);
                if (player != null && player.isOnline()) {
                    action.accept(player);
                }
            }
        }
    }

    private boolean usesStartFreeze(Match match) {
        String kitId = match.getKitType().getId();
        return "SUMO".equalsIgnoreCase(kitId) || "CAVEUHC".equalsIgnoreCase(kitId)
                || match.getKitType().isBedFight();
    }

    private boolean isCaveUhc(Match match) {
        return "CAVEUHC".equalsIgnoreCase(match.getKitType().getId());
    }
}
