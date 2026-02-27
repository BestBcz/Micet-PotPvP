package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyAccessRestriction;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyPasswordCommand {

    @Command(names = { "party password", "p password", "t password", "team password", "party pass", "p pass", "t pass",
            "team pass", "f password", "f pass" }, permission = "")
    public static void partyPassword(Player sender, @Param(name = "password") String password) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else {
            party.setAccessRestriction(PartyAccessRestriction.PASSWORD);
            party.setPassword(password);

            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.status.password-set")
                    .replace("<password>", password));
        }
    }

}
