package eu.bcz.micetpvp.topfight;

import eu.bcz.micetpvp.kit.Kit;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.match.TeamKitColorUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Runtime-only state used to preserve a player's selected TopFight kit until
 * the match starts and to apply that player's team wool color.
 */
public final class TopFightMatchData {

    private final Match match;
    private final Map<UUID, Kit> selectedKits = new HashMap<>();
    private final TopFightBlockDecayTracker decayTracker;

    public TopFightMatchData(Match match) {
        this.match = match;
        this.decayTracker = new TopFightBlockDecayTracker(match);
    }

    public TopFightBlockDecayTracker getDecayTracker() {
        return decayTracker;
    }

    public void setSelectedKit(Player player, Kit kit) {
        if (kit == null) {
            selectedKits.remove(player.getUniqueId());
        } else {
            selectedKits.put(player.getUniqueId(), kit);
        }
    }

    public void preparePlayersAtStart() {
        decayTracker.start();
        for (MatchTeam team : match.getTeams()) {
            for (UUID playerUuid : team.getAliveMembers()) {
                Player player = Bukkit.getPlayer(playerUuid);
                if (player == null || !player.isOnline()) {
                    continue;
                }

                Kit selectedKit = selectedKits.get(playerUuid);
                if (selectedKit == null) {
                    selectedKit = Kit.ofDefaultKit(match.getKitType());
                    selectedKits.put(playerUuid, selectedKit);
                    selectedKit.apply(player);
                }

                applyTeamWoolColor(player);
            }
        }
    }

    public void applyTeamWoolColor(Player player) {
        TeamKitColorUtils.applyWoolAndLeatherColors(match, player);
    }

    public void clear() {
        decayTracker.clear();
        selectedKits.clear();
    }
}
