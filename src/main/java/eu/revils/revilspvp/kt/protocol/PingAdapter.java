package eu.revils.revilspvp.kt.protocol;

import java.util.Map;
import java.util.UUID;

/** Keep one keep-alive tracker for the whole server. */
public final class PingAdapter {
    public static Map<UUID, Integer> getPing() {
        return net.frozenorb.qlib.protocol.PingAdapter.getPing();
    }

    public static Map<UUID, Integer> getLastReply() {
        return net.frozenorb.qlib.protocol.PingAdapter.getLastReply();
    }

    public static int averagePing() {
        return net.frozenorb.qlib.protocol.PingAdapter.getAveragePing();
    }
}
