package eu.bcz.micetpvp.Micet.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.Micet.botduel.SelectBotDifficultyMenu;
import eu.bcz.micetpvp.Micet.botduel.SelectBotLatencyMenu;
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
            eu.bcz.micetpvp.preference.PreferenceFlow.bot(sender, kitType, () -> 2,
                    () -> ready(sender) && !kitType.isHidden() && kitType.isBotDuelEnabled(),
                    (range, difficulty, latency, kb, mode) -> BotDuelHandler.getInstance().requestBotDuel(sender, kitType, difficulty, latency, range, kb, mode),
                    () -> botduel(sender));
        }, false, "Select a kit for Bot Duel...", KitType::isBotDuelEnabled).openMenu(sender);
    }

    private static boolean ready(Player player) {
        return player.isOnline() && MicetPvP.getInstance().getLobbyHandler().isInLobby(player)
                && !MicetPvP.getInstance().getPartyHandler().hasParty(player)
                && !BotDuelHandler.getInstance().hasPendingDuel(player.getUniqueId());
    }

}
