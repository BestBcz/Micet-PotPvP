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
        if (!sender.isOnline() || target == null || !target.isOnline()) return;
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

    private static void acceptParty(Player sender, Party senderParty, Party targetParty, PartyDuelInvite invite) {
        if (invite.getKitType().isHidden()) return;
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();

        if (!senderParty.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
            return;
        }

        if (!MicetPvPValidation.canAcceptDuel(senderParty, targetParty, sender)) {
            return;
        }
        if (invite.isExpired() || !invite.getSenderLeader().equals(targetParty.getLeader())) {
            sender.sendMessage(ChatColor.RED + "邀请已过期或邀请方队长已变更，请重新邀请。"); return;
        }
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(invite.getKitType(), invite.getKbSelection(), sender)) return;
        if (!eu.bcz.micetpvp.party.replay.PartyReplayHandler.getInstance().validate(
                new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_VS_PARTY, senderParty, targetParty), sender, null)) return;

        Match match = matchHandler.startMatch(
                ImmutableList.of(new MatchTeam(senderParty.getMembers()), new MatchTeam(targetParty.getMembers())),
                invite.getKitType(),
                false,
                false, new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_VS_PARTY, senderParty, targetParty).withKbSelection(invite.getKbSelection()).withBuildUhcMode(invite.getBuildUhcMode()), invite.getMapRange()
        );

        if (match != null) {
            // only remove invite if successful
            duelHandler.removeInvite(invite);
        } else {
            senderParty.message(MicetPvP.getInstance().getMessageConfig().get("duel.start-error"));
            targetParty.message(MicetPvP.getInstance().getMessageConfig().get("duel.start-error"));
        }
    }

    /** Accept exactly the invitation validated by the rematch button, never a replacement. */
    public static void acceptInvite(Player sender, Player target, PlayerDuelInvite invite) {
        if (invite == null || target == null || !sender.isOnline() || !target.isOnline()
                || !invite.getSender().equals(target.getUniqueId())
                || !invite.getTarget().equals(sender.getUniqueId())
                || MicetPvP.getInstance().getPartyHandler().hasParty(sender)
                || MicetPvP.getInstance().getPartyHandler().hasParty(target)) return;
        acceptPlayer(sender, target, invite);
    }

    private static void acceptPlayer(Player sender, Player target, DuelInvite invite) {
        if (invite.getKitType().isHidden()) return;
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        DuelHandler duelHandler = MicetPvP.getInstance().getDuelHandler();

        if (!duelHandler.isActiveInvite(invite) || !MicetPvPValidation.canAcceptDuel(sender, target)) {
            return;
        }
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(invite.getKitType(), invite.getKbSelection(), sender)) return;
        if (!eu.bcz.micetpvp.preference.PreferenceFlow.duelPlayersReady(sender,
                java.util.Arrays.asList(sender.getUniqueId(), target.getUniqueId()))) return;

        Match match = matchHandler.startMatch(
                ImmutableList.of(new MatchTeam(sender.getUniqueId()), new MatchTeam(target.getUniqueId())),
                invite.getKitType(),
                false,
                true, eu.bcz.micetpvp.match.MatchContext.GENERIC.withKbSelection(invite.getKbSelection()).withBuildUhcMode(invite.getBuildUhcMode()), invite.getMapRange() // fixed invitation snapshot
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
