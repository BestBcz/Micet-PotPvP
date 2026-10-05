package eu.bcz.micetpvp.builduhc;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.revils.revilspvp.kt.util.Callback;
import org.bukkit.entity.Player;

import java.util.UUID;

public final class BuildUhcRules {
    private BuildUhcRules() {}

    public static boolean isKit(KitType kit) {
        return kit != null && "BuildUHC".equalsIgnoreCase(kit.getId());
    }

    public static void choose(Player player, KitType kit, Callback<BuildUhcMode> callback) {
        if (isKit(kit)) new SelectBuildUhcModeMenu(callback, null).openMenu(player);
        else callback.callback(BuildUhcMode.NORMAL);
    }

    public static void chooseQueue(Player player, KitType kit, boolean ranked, boolean party,
            Callback<BuildUhcMode> callback) {
        if (isKit(kit)) new SelectBuildUhcModeMenu(callback, mode -> MicetPvP.getInstance().getQueueHandler()
                .getBuildUhcPopulation(kit, ranked, party, mode)).openMenu(player);
        else callback.callback(BuildUhcMode.NORMAL);
    }

    public static boolean allowsSelfArrow(Match match, UUID shooter, UUID victim) {
        if (match == null || shooter == null || !shooter.equals(victim)
                || !isKit(match.getKitType()) || match.getState() != MatchState.IN_PROGRESS
                || match.getContext().getBuildUhcMode() != BuildUhcMode.BOWBOOST) return false;
        MatchTeam team = match.getTeam(victim);
        return team != null && team.isAlive(victim);
    }
}
