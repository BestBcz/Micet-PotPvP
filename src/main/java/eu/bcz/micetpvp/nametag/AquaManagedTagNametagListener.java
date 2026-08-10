package eu.bcz.micetpvp.nametag;

import me.activated.core.api.events.impl.PlayerTagEquipmentChangeEvent;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Bridges AquaCore's tag state to MicetPvP's qLib nametag provider. */
public final class AquaManagedTagNametagListener implements Listener {

    @EventHandler
    public void onTagEquipmentChange(PlayerTagEquipmentChangeEvent event) {
        if (!event.isNameTagChanged()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || !player.isOnline()) {
            return;
        }
        MicetPvPNametagProvider.clearCache(player);
        FrozenNametagHandler.reloadPlayer(player);
        FrozenNametagHandler.reloadOthersFor(player);
    }
}
