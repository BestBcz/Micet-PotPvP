package eu.bcz.micetpvp;

import eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

@Getter
public class MicetPvPCache implements Runnable {

    private int onlineCount = 0;
    private int fightsCount = 0;
    private int queuesCount = 0;

    @Override
    public void run() {
        int playerCount = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!BotStoragePolicy.isBot(player.getUniqueId())) {
                playerCount++;
            }
        }
        onlineCount = playerCount;
        fightsCount = MicetPvP.getInstance().getMatchHandler().countPlayersPlayingInProgressMatches();
        queuesCount = MicetPvP.getInstance().getQueueHandler().getQueuedCount();
    }

}
