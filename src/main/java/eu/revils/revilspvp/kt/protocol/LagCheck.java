package eu.revils.revilspvp.kt.protocol;

import eu.revils.revilspvp.kt.protocol.event.ServerLaggedOutEvent;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import java.util.Collection;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

public final class LagCheck extends BukkitRunnable {
    @Override
    public void run() {
        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        int count = players.size();
        if (count < 100) return;
        int lagging = 0;
        for (Player player : players) {
            if (PlayerUtils.isLagging(player)) lagging++;
        }
        if (lagging * 100 / count >= 30) {
            Bukkit.getPluginManager().callEvent(new ServerLaggedOutEvent(PingAdapter.averagePing()));
        }
    }
}
