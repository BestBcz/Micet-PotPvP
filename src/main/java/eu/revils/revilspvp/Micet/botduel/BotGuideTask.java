package eu.revils.revilspvp.Micet.botduel;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.match.Match;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.UUID;

/**
 * Periodically sends "Guide" data from the server to the bot proxy.
 * This allows the bot to "see" the world without needing to parse packets
 * locally.
 */
public class BotGuideTask extends BukkitRunnable {

    @Override
    public void run() {
        BotDuelHandler handler = BotDuelHandler.getInstance();

        for (UUID botUuid : handler.getActiveBots()) {
            Match match = handler.getBotMatch(botUuid);
            UUID targetUuid = handler.getBotTarget(botUuid);

            if (match == null || targetUuid == null) {
                continue;
            }

            // Ensure bot is still part of a playing match
            if (match.getState() != eu.revils.revilspvp.match.MatchState.IN_PROGRESS) {
                // If match ended, we shouldn't send updates. Handler usually cleans up, but
                // just in case.
                continue;
            }

            Player bot = Bukkit.getPlayer(botUuid);
            Player target = Bukkit.getPlayer(targetUuid);

            // Ensure both are online and valid
            if (bot == null || target == null || !bot.isOnline() || !target.isOnline()) {
                continue;
            }

            // Only send if match is in progress
            sendGuideData(bot, target);
        }
    }

    private void sendGuideData(Player bot, Player target) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF("BotGuide");

        // Identifiers
        out.writeLong(bot.getUniqueId().getMostSignificantBits());
        out.writeLong(bot.getUniqueId().getLeastSignificantBits());
        out.writeLong(target.getUniqueId().getMostSignificantBits());
        out.writeLong(target.getUniqueId().getLeastSignificantBits());

        // Bot Data
        Location botLoc = bot.getLocation();
        out.writeDouble(botLoc.getX());
        out.writeDouble(botLoc.getY());
        out.writeDouble(botLoc.getZ());
        out.writeFloat(botLoc.getYaw());
        out.writeFloat(botLoc.getPitch());

        // Target Data
        Location targetLoc = target.getLocation();
        out.writeDouble(targetLoc.getX());
        out.writeDouble(targetLoc.getY());
        out.writeDouble(targetLoc.getZ());
        out.writeFloat(targetLoc.getYaw());
        out.writeFloat(targetLoc.getPitch());

        // Target Velocity
        Vector targetVel = target.getVelocity();
        out.writeDouble(targetVel.getX());
        out.writeDouble(targetVel.getY());
        out.writeDouble(targetVel.getZ());

        // Status
        out.writeDouble(bot.getHealth());
        out.writeDouble(target.getHealth());
        out.writeInt(bot.getFoodLevel());
        out.writeFloat(bot.getSaturation());
        out.writeBoolean(target.isBlocking());

        // Send via Plugin Message
        // We can send it via the bot player connection
        bot.sendPluginMessage(RevilsPvP.getInstance(), "MineralBot", out.toByteArray());
    }
}
