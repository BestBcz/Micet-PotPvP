package eu.bcz.micetpvp;

import lombok.Getter;
import org.bukkit.Bukkit;

@Getter
public class MicetPvPCache implements Runnable {

    private int onlineCount = 0;
    private int fightsCount = 0;
    private int queuesCount = 0;

    @Override
    public void run() {
        onlineCount = Bukkit.getOnlinePlayers().size();
        fightsCount = MicetPvP.getInstance().getMatchHandler().countPlayersPlayingInProgressMatches();
        queuesCount = MicetPvP.getInstance().getQueueHandler().getQueuedCount();
    }

}
