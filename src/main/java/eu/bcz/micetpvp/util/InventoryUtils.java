package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.lobby.LobbyUtils;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchUtils;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class InventoryUtils {

    public static final long RESET_DELAY_TICKS = 2L;

    public static void resetInventoryDelayed(Player player) {
        Runnable task = () -> resetInventoryNow(player);
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), task, RESET_DELAY_TICKS);
    }

    public static void resetInventoryNow(Player player) {
        if (!player.isOnline()) return;
        if (MicetPvP.getInstance().getPostMatchItemController() != null
                && MicetPvP.getInstance().getPostMatchItemController().refresh(player)) return;
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        if (matchHandler.isPlayingOrSpectatingMatch(player)) {
            MatchUtils.resetInventory(player);
        } else {
            LobbyUtils.resetInventory(player);
        }
    }

}
