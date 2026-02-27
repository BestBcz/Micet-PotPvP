package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.entity.Player;

public final class PartyDisbandCommand {

    @Command(names = { "party disband", "p disband", "t disband", "team disband", "f disband" }, permission = "")
    public static void partyDisband(Player sender) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
            return;
        }

        if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
            return;
        }

        party.disband();
    }

}