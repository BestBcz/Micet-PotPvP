package eu.bcz.micetpvp.nametag;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.tab.TablistHandler;
import me.activated.core.api.events.impl.PlayerNameColorChangeEvent;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Bridges AquaCore /color updates to MicetPvP's qLib nametag provider and custom tablist. */
public final class AquaNameColorListener implements Listener {

    @EventHandler
    public void onNameColorChange(PlayerNameColorChangeEvent event) {
        Player player = event.getPlayer();
        if (player == null || !player.isOnline()) {
            return;
        }
        FrozenNametagHandler.reloadPlayer(player);
        MicetPvP plugin = MicetPvP.getInstance();
        TablistHandler tablistHandler = plugin == null ? null : plugin.getTablistHandler();
        if (tablistHandler != null) {
            tablistHandler.refreshNow();
        }
    }
}
