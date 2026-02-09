package eu.revils.revilspvp.Micet.command;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.Micet.botduel.BotDuelHandler;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kittype.menu.select.SelectKitTypeMenu;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class BotDuelCommand {

    @Command(names = { "botduel" }, permission = "")
    public static void botduel(Player sender) {
        if (!RevilsPvP.getInstance().getLobbyHandler().isInLobby(sender)) {
            sender.sendMessage(ChatColor.RED + "You must be in the lobby to duel a bot.");
            return;
        }

        if (RevilsPvP.getInstance().getPartyHandler().hasParty(sender)) {
            sender.sendMessage(ChatColor.RED + "You cannot be in a party to duel a bot.");
            return;
        }

        // Check if player already has a pending bot duel
        if (BotDuelHandler.getInstance().hasPendingDuel(sender.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "You already have a pending bot duel request. Please wait...");
            return;
        }

        new SelectKitTypeMenu(kitType -> {
            sender.closeInventory();

            if (kitType.isHidden()) {
                sender.sendMessage(ChatColor.RED + "This kit is currently disabled.");
                return;
            }

            try {
                // Register pending duel on the Spigot side
                BotDuelHandler.getInstance().registerPendingDuel(sender.getUniqueId(), kitType.getId());

                // Send request to Velocity to spawn the bot
                ByteArrayDataOutput out = ByteStreams.newDataOutput();
                out.writeUTF("BotDuel"); // Subchannel for Proxy listener
                out.writeUTF(sender.getUniqueId().toString()); // Player UUID
                out.writeUTF(RevilsPvP.getInstance().getRemoteServerName()); // Current Server Name
                out.writeUTF(kitType.getId()); // Kit ID string

                sender.sendPluginMessage(RevilsPvP.getInstance(), "MineralBot", out.toByteArray());
                sender.sendMessage(ChatColor.GREEN + "Requesting bot duel... (" + kitType.getDisplayName() + ")");
                sender.sendMessage(ChatColor.GRAY + "A bot opponent will join shortly...");
            } catch (Exception e) {
                sender.sendMessage(ChatColor.RED + "Failed to send bot duel request.");
                BotDuelHandler.getInstance().consumePendingDuel(sender.getUniqueId()); // Clean up
                e.printStackTrace();
            }

        }, "Select a kit for Bot Duel...", KitType::isBotDuelEnabled).openMenu(sender);
    }
}

