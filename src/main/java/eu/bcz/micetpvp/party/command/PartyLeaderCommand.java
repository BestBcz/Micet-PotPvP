package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.party.Party;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class PartyLeaderCommand {

    @Command(names = { "party leader", "p leader", "t leader", "team leader", "leader", "f leader" }, permission = "")
    public static void partyLeader(Player sender, @Param(name = "player") Player target) {
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else if (!party.isMember(target.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.promote.not-member")
                    .replace("<player>", target.getName()));
        } else if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.promote.self"));
        } else {
            BotDuelHandler.getInstance().cancelPendingForParticipant(sender.getUniqueId(),
                    ChatColor.RED + "Bot match setup was cancelled because the party leader changed.");
            party.setLeader(target);
        }
    }

}
