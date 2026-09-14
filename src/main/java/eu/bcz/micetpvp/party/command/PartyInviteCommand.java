package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import eu.bcz.micetpvp.tournament.TournamentHandler;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

public final class PartyInviteCommand {
    private static final java.util.Map<String, InviteRequest> requests = new java.util.HashMap<>();

    private static final class InviteRequest {
        final UUID partyId, requester, target;
        InviteRequest(Party party, Player requester, Player target) {
            this.partyId = party.getPartyId();
            this.requester = requester.getUniqueId();
            this.target = target.getUniqueId();
        }
    }

    public static void invalidateRequests(Party party) {
        requests.values().removeIf(request -> request.partyId.equals(party.getPartyId())
                && !party.isMember(request.requester));
    }

    public static void clearRequests(Party party) {
        requests.values().removeIf(request -> request.partyId.equals(party.getPartyId()));
    }

    public static void refreshRequests(Party party) {
        Player leader = Bukkit.getPlayer(party.getLeader());
        if (leader == null) return;
        requests.forEach((token, request) -> {
            if (request.partyId.equals(party.getPartyId())) {
                Player target = Bukkit.getPlayer(request.target);
                if (target != null) leader.spigot().sendMessage(createInviteButton(target, token));
            }
        });
    }

    @Command(names = { "party confirminvite", "p confirminvite" }, permission = "")
    public static void confirmInvite(Player sender, @Param(name = "request") String token) {
        InviteRequest request = requests.get(token);
        Party party = MicetPvP.getInstance().getPartyHandler().getParty(sender);
        if (request == null || party == null || !party.getPartyId().equals(request.partyId)
                || !party.isLeader(sender.getUniqueId()) || !party.isMember(request.requester)) {
            sender.sendMessage(ChatColor.RED + "This invitation request is expired or you are not its current party leader.");
            return;
        }
        Player target = Bukkit.getPlayer(request.target);
        if (target == null) return;
        requests.remove(token);
        partyInvite(sender, target);
    }

    @Command(names = { "party invite", "p invite", "t invite", "team invite", "invite", "inv", "party inv", "p inv",
            "t inv", "team invite", "f invite", "f inv" })
    public static void partyInvite(Player sender, @Param(name = "player") Player target) {
        TournamentHandler tournamentHandler = MicetPvP.getInstance().getTournamentHandler();
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        Party party = partyHandler.getParty(sender);

        if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.self-error"));
            return;
        }

        if (sender.hasMetadata("ModMode")) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.silent-mode-error"));
            return;
        }

        if (party != null) {
            if (party.isMember(target.getUniqueId())) {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.already-member")
                        .replace("<player>", target.getName()));
                return;
            }

            if (party.getInvite(target.getUniqueId()) != null) {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.already-pending")
                        .replace("<player>", target.getName()));
                return;
            }

            /*
             * if (party.getMembers().size() !=
             * tournamentHandler.getTournament().getRequiredPartySize() &&
             * tournamentHandler.isInTournament(party)) {
             * sender.sendMessage(ChatColor.RED +
             * "Your party currently exceeds the required members amount for the tournament."
             * );
             * return;
             * }
             */
        }

        if (partyHandler.hasParty(target)) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.target-already-in-party")
                    .replace("<player>", target.getName()));
            return;
        }

        // only create party if validations succeed
        party = partyHandler.getOrCreateParty(sender);

        if (party.getMembers().size() >= Party.MAX_SIZE && !sender.isOp()) { // I got the permission from "/party invite
                                                                             // **" below
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.limit-reached")
                    .replace("<limit>", String.valueOf(Party.MAX_SIZE)));
            return;
        }

        if (party.isLeader(sender.getUniqueId())) {
            party.invite(target);
        } else {
            askLeaderToInvite(party, sender, target);
        }
    }

    @Command(names = { "party invite **", "p invite **", "t invite **", "team invite **", "invite **", "inv **",
            "party inv **", "p inv **", "t inv **", "team invite **", "f invite **", "f inv **" }, permission = "op")
    public static void partyInviteAll(Player sender) {
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        Party party = partyHandler.getOrCreateParty(sender);

        if (sender.hasMetadata("ModMode")) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.silent-mode-error"));
            return;
        }

        int sent = 0;

        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID playerUuid = player.getUniqueId();
            boolean isMember = party.isMember(playerUuid);
            boolean hasInvite = party.getInvite(playerUuid) != null;

            if (!isMember && !hasInvite) {
                party.invite(player);
                sent++;
            }
        }

        if (sent == 0) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.no-invites-sent"));
        } else {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.sent-multiple")
                    .replace("<count>", String.valueOf(sent)));
        }
    }

    private static void askLeaderToInvite(Party party, Player requester, Player target) {
        requester.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.request-sent")
                .replace("<player>", target.getDisplayName()));

        Player leader = Bukkit.getPlayer(party.getLeader());

        // should never happen
        if (leader == null) {
            return;
        }

        leader.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.invite.request-received")
                .replace("<player>", requester.getDisplayName())
                .replace("<target>", target.getDisplayName()));
        String token = UUID.randomUUID().toString();
        InviteRequest request = new InviteRequest(party, requester, target);
        requests.put(token, request);
        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> requests.remove(token, request), 600L);
        leader.spigot().sendMessage(createInviteButton(target, token));
    }

    private static TextComponent createInviteButton(Player target, String token) {
        BaseComponent[] hoverTooltip = {
                new TextComponent(MicetPvP.getInstance().getMessageConfig().get("party.invite.click-tooltip")) };
        HoverEvent.Action showText = HoverEvent.Action.SHOW_TEXT;
        ClickEvent.Action runCommand = ClickEvent.Action.RUN_COMMAND;

        TextComponent inviteButton = new TextComponent(
                MicetPvP.getInstance().getMessageConfig().get("party.invite.click-to-invite"));

        inviteButton.setColor(ChatColor.AQUA);
        inviteButton.setHoverEvent(new HoverEvent(showText, hoverTooltip));
        inviteButton.setClickEvent(new ClickEvent(runCommand, "/p confirminvite " + token));

        return inviteButton;
    }

}