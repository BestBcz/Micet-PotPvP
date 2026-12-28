package eu.revils.revilspvp.kt.menu.protocol;

import java.util.Set;
import java.util.UUID;

/** Public compatibility accessor. qLib owns the PacketEvents inventory listener. */
public final class InventoryAdapter {
    public static Set<UUID> getCurrentlyOpen() {
        return net.frozenorb.qlib.protocol.InventoryAdapter.getCurrentlyOpen();
    }
}
