package eu.revils.revilspvp.party.command;

import eu.revils.revilspvp.RevilsPvPLang;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.party.Party;
import eu.revils.revilspvp.party.PartyAccessRestriction;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyPasswordCommand {

    @Command(names = { "party password", "p password", "t password", "team password", "party pass", "p pass", "t pass",
            "team pass", "f password", "f pass" }, permission = "")
    public static void partyPassword(Player sender, @Param(name = "password") String password) {
        Party party = RevilsPvP.getInstance().getPartyHandler().getParty(sender);

        if (party == null) {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else {
            party.setAccessRestriction(PartyAccessRestriction.PASSWORD);
            party.setPassword(password);

            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("party.status.password-set")
                    .replace("<password>", password));
        }
    }

}
