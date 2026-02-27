package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyKickCommand {

    @Command(names = { "party kick", "p kick", "t kick", "team kick", "f kick" }, permission = "")
    public static void partyKick(Player sender, @Param(name = "player") Player target) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.kick.self"));
        } else if (!party.isMember(target.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.kick.not-member")
                    .replace("<player>", target.getName()));
        } else {
            party.kick(target);
        }
    }

}