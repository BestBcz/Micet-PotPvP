package eu.bcz.micetpvp.util;

import com.github.retrooper.packetevents.PacketEvents;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** Private feedback for the two supported 1.7 protocols. Leave native clients alone. */
public final class LegacyFeedback {
    private LegacyFeedback() {}

    public static void playOrb(Player recipient) {
        var api = PacketEvents.getAPI();
        if (api == null || !recipient.isOnline()) return;

        var version = api.getPlayerManager().getClientVersion(recipient);
        if (version == null) return;
        int protocol = version.getProtocolVersion();
        if (protocol == 4 || protocol == 5) {
            recipient.playSound(recipient.getLocation(), Sound.ORB_PICKUP, 1F, 1F);
        }
    }
}
