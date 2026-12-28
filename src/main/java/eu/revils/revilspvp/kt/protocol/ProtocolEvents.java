package eu.revils.revilspvp.kt.protocol;

import eu.revils.revilspvp.kt.protocol.event.PlayerCloseInventoryEvent;
import eu.revils.revilspvp.kt.protocol.event.PlayerOpenInventoryEvent;
import eu.revils.revilspvp.kt.protocol.event.ServerLaggedOutEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Forward the existing plugin events without installing duplicate packet listeners. */
public final class ProtocolEvents implements Listener {
    @EventHandler public void open(net.frozenorb.qlib.protocol.event.PlayerOpenInventoryEvent event) {
        Bukkit.getPluginManager().callEvent(new PlayerOpenInventoryEvent(event.getPlayer()));
    }

    @EventHandler public void close(net.frozenorb.qlib.protocol.event.PlayerCloseInventoryEvent event) {
        Bukkit.getPluginManager().callEvent(new PlayerCloseInventoryEvent(event.getPlayer()));
    }

    @EventHandler public void lag(net.frozenorb.qlib.protocol.event.ServerLaggedOutEvent event) {
        Bukkit.getPluginManager().callEvent(new ServerLaggedOutEvent(event.getAveragePing()));
    }
}
