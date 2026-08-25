package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.party.PartyUtils;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.entity.Player;

public final class PartyTeamSplitCommand {

    @Command(names = {
            "party teamsplit", "party split", "p teamsplit", "p split",
            "t teamsplit", "t split", "team teamsplit", "team split", "f teamsplit", "f split"
    }, permission = "")
    public static void partyTeamSplit(Player sender) {
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        Party party = partyHandler.getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvPLang.NOT_IN_PARTY);
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvPLang.NOT_LEADER_OF_PARTY);
        } else {
            PartyUtils.startTeamSplit(party, sender);
        }
    }

}
