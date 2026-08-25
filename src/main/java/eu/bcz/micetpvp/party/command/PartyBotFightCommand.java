package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.Micet.botduel.SelectBotDifficultyMenu;
import eu.bcz.micetpvp.Micet.botduel.SelectBotLatencyMenu;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyBotFightCommand {

    @Command(names = {
            "party botfight", "party bot", "p botfight", "p bot",
            "t botfight", "team botfight", "f botfight"
    }, permission = "")
    public static void partyBotFight(Player sender) {
        Party party = getPartyReadyToStart(sender);
        if (party == null) {
            return;
        }

        if (BotDuelHandler.getInstance().hasPendingDuel(sender.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "You already have a pending bot match request. Please wait...");
            return;
        }

        new SelectKitTypeMenu(kitType -> {
            if (getPartyReadyToStart(sender) == null) {
                return;
            }

            sender.closeInventory();
            new SelectBotDifficultyMenu(kitType, difficulty -> {
                if (getPartyReadyToStart(sender) == null) {
                    return;
                }

                sender.closeInventory();
                new SelectBotLatencyMenu(kitType, difficulty, latencyMillis -> {
                    Party currentParty = getPartyReadyToStart(sender);
                    if (currentParty == null) {
                        return;
                    }

                    sender.closeInventory();
                    BotDuelHandler.getInstance().requestPartyBotFight(
                            sender,
                            currentParty.getMembers(),
                            kitType,
                            difficulty,
                            latencyMillis
                    );
                }).openMenu(sender);
            }).openMenu(sender);
        }, false, "Select a kit for Party Vs Bot...", KitType::isBotDuelEnabled).openMenu(sender);
    }

    private static Party getPartyReadyToStart(Player sender) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);
        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
            return null;
        }
        if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
            return null;
        }
        if (!MicetPvPValidation.canStartFfa(party, sender)) {
            return null;
        }
        return party;
    }
}
