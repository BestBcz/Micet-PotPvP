package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.party.PartyInvite;
import eu.bcz.micetpvp.tournament.TournamentHandler;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;

public final class PartyJoinCommand {

    @Command(names = { "party acceptinvite", "p acceptinvite" }, permission = "")
    public static void acceptInvite(Player sender, @Param(name = "party") String id) {
        Party party;
        try {
            party = eu.bcz.micetpvp.party.replay.PartyReplayHandler.findParty(java.util.UUID.fromString(id));
        } catch (IllegalArgumentException invalidId) {
            sender.sendMessage(ChatColor.RED + "Invalid party invitation.");
            return;
        }
        if (party == null || party.getInvite(sender.getUniqueId()) == null) {
            sender.sendMessage(ChatColor.RED + "This party invitation has expired.");
            return;
        }
        if (MicetPvP.getInstance().getPartyHandler().hasParty(sender)) {
            sender.sendMessage(ChatColor.RED + "You are already in a party.");
            return;
        }
        party.join(sender);
    }

    // default value for password parameter used to detect that password
    // wasn't provided. No Optional<String> :(
    private static final String NO_PASSWORD_PROVIDED = "revils_best_eu";

    @Command(names = { "party join", "p join", "t join", "team join", "f join" }, permission = "")
    public static void partyJoin(Player sender, @Param(name = "player") Player target,
            @Param(name = "password", defaultValue = NO_PASSWORD_PROVIDED) String providedPassword) {
        TournamentHandler tournamentHandler = MicetPvP.getInstance().getTournamentHandler();
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        Party targetParty = partyHandler.getParty(target);

        if (partyHandler.hasParty(sender)) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.join.already-in-party"));
            return;
        }

        /*
         * if (!partyHandler.hasParty(sender)) {
         * if (targetParty.getMembers().size() !=
         * tournamentHandler.getTournament().getRequiredPartySize()) {
         * sender.sendMessage(ChatColor.RED +
         * "The party you are trying to join exceeds the required members to join the tournament."
         * );
         * return;
         * }
         * }
         */

        if (targetParty == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.join.target-not-in-party")
                    .replace("<player>", target.getName()));
            return;
        }

        PartyInvite invite = targetParty.getInvite(sender.getUniqueId());

        switch (targetParty.getAccessRestriction()) {
            case PUBLIC:
                targetParty.join(sender);
                break;
            case INVITE_ONLY:
                if (invite != null) {
                    targetParty.join(sender);
                } else {
                    sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.join.no-invite"));
                }
                break;
            case PASSWORD:
                if (providedPassword.equals(NO_PASSWORD_PROVIDED) && invite == null) {
                    List<String> passwordMessages = MicetPvP.getInstance().getMessageConfig()
                            .getList("party.join.password-required");
                    if (passwordMessages != null) {
                        for (String msg : passwordMessages) {
                            sender.sendMessage(msg.replace("<party>", target.getName()));
                        }
                    }
                    return;
                }
                String correctPassword = targetParty.getPassword();
                if (invite == null && !correctPassword.equals(providedPassword)) {
                    sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.join.invalid-password"));
                } else {
                    targetParty.join(sender);
                }
                break;
            default:
                break;
        }
    }

}