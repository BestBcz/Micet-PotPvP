package eu.revils.revilspvp.kt.menu.protocol;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.menu.protocol.event.PlayerCloseInventoryEvent;
import eu.revils.revilspvp.kt.menu.protocol.event.PlayerOpenInventoryEvent;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class InventoryAdapter extends PacketAdapter {
    @Getter private static final Set<UUID> currentlyOpen = ConcurrentHashMap.newKeySet();

    public InventoryAdapter() {
        super(MicetPvP.getInstance(), PacketType.Play.Client.CLIENT_COMMAND, PacketType.Play.Client.CLOSE_WINDOW);
    }

    @Override
    public void onPacketReceiving(PacketEvent event) {
        Player player = event.getPlayer();
        PacketContainer packet = event.getPacket();
        if (packet.getType() == PacketType.Play.Client.CLIENT_COMMAND && packet.getClientCommands().size() != 0
                && packet.getClientCommands().read(0) == EnumWrappers.ClientCommand.OPEN_INVENTORY_ACHIEVEMENT
                && currentlyOpen.add(player.getUniqueId())) {
            Bukkit.getScheduler().scheduleSyncDelayedTask(MicetPvP.getInstance(),
                    () -> Bukkit.getPluginManager().callEvent(new PlayerOpenInventoryEvent(player)));
        } else if (packet.getType() == PacketType.Play.Client.CLOSE_WINDOW && currentlyOpen.remove(player.getUniqueId())) {
            Bukkit.getScheduler().scheduleSyncDelayedTask(MicetPvP.getInstance(),
                    () -> Bukkit.getPluginManager().callEvent(new PlayerCloseInventoryEvent(player)));
        }
    }
}
