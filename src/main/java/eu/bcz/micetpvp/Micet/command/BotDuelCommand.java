package eu.bcz.micetpvp.Micet.command;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.Micet.botduel.PendingBotDuel;
import eu.bcz.micetpvp.Micet.botduel.SelectBotDifficultyMenu;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class BotDuelCommand {

    @Command(names = { "botduel" }, permission = "")
    public static void botduel(Player sender) {
        if (!MicetPvP.getInstance().getLobbyHandler().isInLobby(sender)) {
            sender.sendMessage(ChatColor.RED + "You must be in the lobby to duel a bot.");
            return;
        }

        if (MicetPvP.getInstance().getPartyHandler().hasParty(sender)) {
            sender.sendMessage(ChatColor.RED + "You cannot be in a party to duel a bot.");
            return;
        }

        if (BotDuelHandler.getInstance().hasPendingDuel(sender.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "You already have a pending bot duel request. Please wait...");
            return;
        }

        new SelectKitTypeMenu(kitType -> {
            if (kitType.isHidden()) {
                sender.sendMessage(ChatColor.RED + "This kit is currently disabled.");
                return;
            }

            sender.closeInventory();
            new SelectBotDifficultyMenu(kitType, difficulty -> {
                sender.closeInventory();
                requestBotDuel(sender, kitType, difficulty);
            }).openMenu(sender);
        }, false, "Select a kit for Bot Duel...", KitType::isBotDuelEnabled).openMenu(sender);
    }

    private static void requestBotDuel(Player sender, KitType kitType, BotDifficulty difficulty) {
        try {
            PendingBotDuel pendingDuel = BotDuelHandler.getInstance().registerPendingDuel(
                    sender.getUniqueId(),
                    kitType.getId(),
                    difficulty
            );

            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("BotDuel");
            out.writeUTF(sender.getUniqueId().toString());
            out.writeUTF(MicetPvP.getInstance().getRemoteServerName());
            out.writeUTF(kitType.getId());
            out.writeUTF(difficulty.getId());
            out.writeUTF(pendingDuel.getRequestToken());

            sender.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", out.toByteArray());
            sender.sendMessage(ChatColor.AQUA + "Requesting bot duel... ("
                    + ChatColor.stripColor(kitType.getDisplayName())
                    + ", "
                    + difficulty.getFormattedName()
                    + ChatColor.AQUA
                    + ")");
            sender.sendMessage(ChatColor.GRAY + "A "
                    + difficulty.getFormattedName()
                    + ChatColor.GRAY
                    + " bot opponent will join shortly...");
        } catch (Exception e) {
            sender.sendMessage(ChatColor.RED + "Failed to send bot duel request.");
            BotDuelHandler.getInstance().consumePendingDuel(sender.getUniqueId());
            e.printStackTrace();
        }
    }
}
