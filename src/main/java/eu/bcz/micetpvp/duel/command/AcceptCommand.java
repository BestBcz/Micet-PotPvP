package eu.bcz.micetpvp.duel.command;

import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.duel.PlayerDuelInvite;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.duel.DuelInvite;
import eu.bcz.micetpvp.duel.PartyDuelInvite;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class AcceptCommand {

    @Command(names = { "accept" }, permission = "")
    public static void accept(Player sender, @Param(name = "player") Player target) {
        if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.accept.self-error"));
            return;
        }

        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();

        Party senderParty = partyHandler.getParty(sender);
        Party targetParty = partyHandler.getParty(target);

        if (senderParty != null && targetParty != null) {
            // party accepting from party (legal)
            PartyDuelInvite invite = duelHandler.findInvite(targetParty, senderParty);

            if (invite != null) {
                acceptParty(sender, senderParty, targetParty, invite);
            } else {
                // we grab the leader's name as the member targeted might not be the leader
                String leaderName = MicetPvP.getInstance().getUuidCache().name(targetParty.getLeader());
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.accept.party-no-invite")
                        .replace("<player>", leaderName));
            }
        } else if (senderParty == null && targetParty == null) {
            // player accepting from player (legal)
            PlayerDuelInvite invite = duelHandler.findInvite(target, sender);

            if (invite != null) {
                acceptPlayer(sender, target, invite);
            } else {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.accept.no-invite")
                        .replace("<player>", target.getName()));
            }
        } else if (senderParty == null) {
            // player accepting from party (illegal)
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.accept.no-invite")
                    .replace("<player>", target.getName()));
        } else {
            // party accepting from player (illegal)
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.accept.party-no-invite")
                    .replace("<player>", target.getName()));
        }
    }

    private static void acceptParty(Player sender, Party senderParty, Party targetParty, DuelInvite invite) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();

        if (!senderParty.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
            return;
        }

        if (!MicetPvPValidation.canAcceptDuel(senderParty, targetParty, sender)) {
            return;
        }

        Match match = matchHandler.startMatch(
                ImmutableList.of(new MatchTeam(senderParty.getMembers()), new MatchTeam(targetParty.getMembers())),
                invite.getKitType(),
                false,
                false, new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_VS_PARTY, senderParty, targetParty)
        );

        if (match != null) {
            // only remove invite if successful
            duelHandler.removeInvite(invite);
        } else {
            senderParty.message(MicetPvP.getInstance().getMessageConfig().get("duel.start-error"));
            targetParty.message(MicetPvP.getInstance().getMessageConfig().get("duel.start-error"));
        }
    }

    private static void acceptPlayer(Player sender, Player target, DuelInvite invite) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();

        if (!MicetPvPValidation.canAcceptDuel(sender, target)) {
            return;
        }

        Match match = matchHandler.startMatch(
                ImmutableList.of(new MatchTeam(sender.getUniqueId()), new MatchTeam(target.getUniqueId())),
                invite.getKitType(),
                false,
                true // see Match#allowRematches
        );

        if (match != null) {
            // only remove invite if successful
            duelHandler.removeInvite(invite);
        } else {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.start-error"));
            target.sendMessage(MicetPvP.getInstance().getMessageConfig().get("duel.start-error"));
        }
    }

}