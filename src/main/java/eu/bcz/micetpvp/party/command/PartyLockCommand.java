package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyAccessRestriction;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyLockCommand {

    @Command(names = { "party lock", "p lock", "t lock", "team lock", "f lock" }, permission = "")
    public static void partyLock(Player sender) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else if (party.getAccessRestriction() == PartyAccessRestriction.INVITE_ONLY) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.status.already-locked"));
        } else {
            party.setAccessRestriction(PartyAccessRestriction.INVITE_ONLY);
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.status.now-locked"));
        }
    }

}
