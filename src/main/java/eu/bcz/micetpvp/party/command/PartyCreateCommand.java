package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyCreateCommand {

    @Command(names = { "party create", "p create", "t create", "team create", "f create" }, permission = "")
    public static void partyCreate(Player sender) {
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();

        if (partyHandler.hasParty(sender)) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.already-in-party"));
            return;
        }

        partyHandler.getOrCreateParty(sender);
        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.created"));
    }

}