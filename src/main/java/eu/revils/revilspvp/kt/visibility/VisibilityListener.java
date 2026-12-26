package eu.revils.revilspvp.kt.visibility;

import eu.bcz.micetpvp.MicetPvP;
import java.util.Collection;
import org.apache.commons.lang.StringUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChatTabCompleteEvent;
import org.bukkit.event.player.PlayerJoinEvent;

public final class VisibilityListener implements Listener {
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        MicetPvP.getInstance().visibilityEngine.update(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTabComplete(PlayerChatTabCompleteEvent event) {
        Collection<String> completions = event.getTabCompletions();
        completions.clear();
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (MicetPvP.getInstance().visibilityEngine.treatAsOnline(target, event.getPlayer())
                    && StringUtils.startsWithIgnoreCase(target.getName(), event.getLastToken())) {
                completions.add(target.getName());
            }
        }
    }
}
