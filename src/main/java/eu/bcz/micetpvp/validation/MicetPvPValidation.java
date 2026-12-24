package eu.bcz.micetpvp.validation;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.queue.QueueHandler;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.locale.MenuText;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@UtilityClass
public final class MicetPvPValidation {

    private static final String CANNOT_DUEL_SELF = ChatColor.RED + "You can't duel yourself!";
    private static final String CANNOT_DUEL_OWN_PARTY = ChatColor.RED + "You can't duel your own party!";

    private static final String CANNOT_DO_THIS_WHILE_IN_PARTY = ChatColor.RED + "You can't do this while in a party!";
    private static final String CANNOT_DO_THIS_WHILE_QUEUED = ChatColor.RED + "You can't do this while queued!";
    private static final String CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY = ChatColor.RED
            + "You can't do this while you're not in the lobby!";
    private static final String CANNOT_DO_THIS_WHILE_IN_MATCH = ChatColor.RED
            + "You can't do this while participating in or spectating a match!";
    private static final String CANNOT_DO_THIS_WHILE_FOLLOWING = ChatColor.RED
            + "You cannot do this while following someone! Type /unfollow to exit.";
    private static final String CANNOT_DO_THIS_IN_SILENT_MODE = ChatColor.RED
            + "You cannot do this while in silent mode!";
    private static final String CANNOT_DO_THIS_WHILST_IN_TOURNAMENT = ChatColor.RED
            + "You cannot do this whilst in the tournament!";

    private static final String TARGET_PARTY_NOT_IN_LOBBY = ChatColor.RED + "That party is not in the lobby!";
    private static final String TARGET_PLAYER_NOT_IN_LOBBY = ChatColor.RED + "That player is not in the lobby!";
    private static final String TARGET_PLAYER_FOLLOWING_SOMEONE = ChatColor.RED
            + "That player is currently following someone!";
    private static final String TARGET_PLAYER_HAS_DUELS_DISABLED = ChatColor.RED + "The player has duels disabled!";
    private static final String TARGET_IN_PARTY = ChatColor.RED + "That player is in a party!";
    private static final String TARGET_PARTY_HAS_DUELS_DISABLED = ChatColor.RED + "The party has duels disabled!";
    private static final String TARGET_PARTY_REACHED_MAXIMUM_SIZE = ChatColor.RED + "The party is full.";
    private static final String TARGET_PARTY_IN_TOURNAMENT = ChatColor.RED + "That party is in a tournament!";

    public static boolean canSendDuel(Player sender, Player target) {
        if (isInSilentMode(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_IN_SILENT_MODE);
            return false;
        }

        if (isInSilentMode(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_IN_SILENT_MODE);
            return false;
        }

        if (sender == target) {
            sender.sendMessage(CANNOT_DUEL_SELF);
            return false;
        }

        // Allow sending duel from lobby OR from an ending match
        if (!isInLobby(sender) && !isInEndingMatch(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        // Allow target to be in lobby OR in an ending match
        if (!isInLobby(target) && !isInEndingMatch(target)) {
            sender.sendMessage(TARGET_PLAYER_NOT_IN_LOBBY);
            return false;
        }

        if (isInAnyEvent(sender) || isInAnyEvent(target)) {
            MenuText.send(sender, "event.cannot-do-in-event");
            return false;
        }

        if (isFollowingSomeone(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_WHILE_FOLLOWING);
            return false;
        }

        if (!getSetting(target, Setting.RECEIVE_DUELS)) {
            sender.sendMessage(TARGET_PLAYER_HAS_DUELS_DISABLED);
            return false;
        }

        return true;
    }

    // sender = the one who typed /accept
    public static boolean canAcceptDuel(Player sender, Player duelSentBy) {
        if (isInSilentMode(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_IN_SILENT_MODE);
            return false;
        }

        if (isInSilentMode(duelSentBy)) {
            sender.sendMessage(CANNOT_DO_THIS_IN_SILENT_MODE);
            return false;
        }

        // Allow accepting duel from lobby OR from an ending match
        if (!isInLobby(sender) && !isInEndingMatch(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        // Allow duelSentBy to be in lobby OR in an ending match
        if (!isInLobby(duelSentBy) && !isInEndingMatch(duelSentBy)) {
            sender.sendMessage(TARGET_PLAYER_NOT_IN_LOBBY);
            return false;
        }

        if (isFollowingSomeone(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_WHILE_FOLLOWING);
            return false;
        }

        if (isFollowingSomeone(duelSentBy)) {
            sender.sendMessage(TARGET_PLAYER_FOLLOWING_SOMEONE);
            return false;
        }

        if (isInAnyEvent(sender) || isInAnyEvent(duelSentBy)) {
            MenuText.send(sender, "event.cannot-do-in-event");
            return false;
        }

        if (isInParty(sender)) {
            sender.sendMessage(CANNOT_DO_THIS_WHILE_IN_PARTY);
            return false;
        }

        if (isInParty(duelSentBy)) {
            sender.sendMessage(TARGET_IN_PARTY);
            return false;
        }

        return true;
    }

    public static boolean canSendDuel(Party sender, Party target, Player initiator) {
        if (sender == target) {
            initiator.sendMessage(CANNOT_DUEL_OWN_PARTY);
            return false;
        }

        if (!isInLobby(initiator)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        Player targetLeader = Bukkit.getPlayer(target.getLeader());
        if (targetLeader == null || !isInLobby(targetLeader)) {
            initiator.sendMessage(TARGET_PARTY_NOT_IN_LOBBY);
            return false;
        }

        if (!getSetting(targetLeader, Setting.RECEIVE_DUELS)) {
            initiator.sendMessage(TARGET_PARTY_HAS_DUELS_DISABLED);
            return false;
        }

        if (isInTournament(sender) || (isInTournament(target))) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILST_IN_TOURNAMENT);
            return false;
        }

        return true;
    }

    public static boolean canAcceptDuel(Party target, Party sender, Player initiator) {
        if (!isInLobby(initiator)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        if (!isInLobby(Bukkit.getPlayer(target.getLeader()))) {
            initiator.sendMessage(TARGET_PLAYER_NOT_IN_LOBBY);
            return false;
        }

        if (isInTournament(target)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILST_IN_TOURNAMENT);
            return false;
        }

        return true;
    }

    public static boolean canInviteParty(Player player, Party party) {
        if (isInTournament(party)) {
            player.sendMessage(CANNOT_DO_THIS_WHILST_IN_TOURNAMENT);
            return false;
        }

        return true;
    }

    public static boolean canJoinParty(Player player, Party party) {
        if (isInParty(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_IN_PARTY);
            return false;
        }

        if (!isInLobby(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        if (isInAnyEvent(player)) {
            MenuText.send(player, "event.cannot-do-in-event");
            return false;
        }

        if (isFollowingSomeone(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_FOLLOWING);
            return false;
        }

        if (party.getMembers().size() >= Party.MAX_SIZE && !Bukkit.getPlayer(party.getLeader()).isOp()) {
            player.sendMessage(TARGET_PARTY_REACHED_MAXIMUM_SIZE);
            return false;
        }

        if (isInTournament(party)) {
            player.sendMessage(TARGET_PARTY_IN_TOURNAMENT);
            return false;
        }

        /*
         * if (party.getMembers().size() >= Party.MAX_SIZE &&
         * !Bukkit.getPlayer(party.getLeader()).isOp()) {
         * player.sendMessage(TARGET_PARTY_REACHED_MAXIMUM_SIZE);
         * return false;
         * }
         */

        return true;
    }

    public static boolean canUseSpectateItem(Player player) {
        if (!isInLobby(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        return canUseSpectateItemIgnoreMatchSpectating(player);
    }

    public static boolean canUseSpectateItemIgnoreMatchSpectating(Player player) {
        if (isInParty(player)) {
            Party party = MicetPvP.getInstance().getPartyHandler().getParty(player);
            if (party == null || !isInTournament(party)) {
                player.sendMessage(CANNOT_DO_THIS_WHILE_IN_PARTY);
                return false;
            }
        }

        if (isInEventArena(player)) {
            MenuText.send(player, "event.cannot-do-in-event");
            return false;
        }

        if (isInQueue(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }

        if (isInMatch(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_IN_MATCH);
            return false;
        }

        if (isFollowingSomeone(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_FOLLOWING);
            return false;
        }

        return true;
    }

    public static boolean canFollowSomeone(Player player) {
        if (isInParty(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_IN_PARTY);
            return false;
        }

        if (isInQueue(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }

        if (isInMatch(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_IN_MATCH);
            return false;
        }

        if (isInAnyEvent(player)) {
            MenuText.send(player, "event.cannot-do-in-event");
            return false;
        }

        if (!(isInLobby(player))) {
            player.sendMessage(ChatColor.RED + "You can't do that here!");
            return false;
        }

        return isInLobby(player);
    }

    public static boolean canJoinQueue(Player player) {
        if (isInSilentMode(player)) {
            player.sendMessage(CANNOT_DO_THIS_IN_SILENT_MODE);
            return false;
        }

        if (isInParty(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_IN_PARTY);
            return false;
        }

        if (isInQueue(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }

        // Allow joining queue from lobby OR from an ending match
        if (!isInLobby(player) && !isInEndingMatch(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        if (isInAnyEvent(player)) {
            MenuText.send(player, "event.cannot-do-in-event");
            return false;
        }

        if (isFollowingSomeone(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_FOLLOWING);
            return false;
        }

        return true;
    }

    public static boolean canJoinQueue(Party party) {
        if (isInQueue(party)) {
            // we shouldn't really message the whole party
            // here, but players should never really be able to click
            // this item while in a queue anyway (and it takes a lot of work
            // to rework this validation to include an initiator)
            party.message(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }

        if (isInTournament(party)) {
            party.message(CANNOT_DO_THIS_WHILST_IN_TOURNAMENT);
            return false;
        }

        return true;
    }

    public static boolean canStartTeamSplit(Party party, Player initiator) {
        return canStartPartyGame(party, initiator);
    }

    public static boolean canStartFfa(Party party, Player initiator) {
        return canStartPartyGame(party, initiator);
    }

    public static boolean canStartBotFight(Party party, Player initiator) {
        return canStartPartyGame(party, initiator);
    }

    public static boolean canJoinPublicEvent(Player player) {
        if (isInSilentMode(player)) {
            player.sendMessage(CANNOT_DO_THIS_IN_SILENT_MODE);
            return false;
        }
        if (isInAnyEvent(player)) {
            MenuText.send(player, "event.already-in-event");
            return false;
        }
        if (isInQueue(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }
        if (!isInLobby(player)) {
            MenuText.send(player, "event.must-be-in-lobby");
            return false;
        }
        if (isFollowingSomeone(player)) {
            player.sendMessage(CANNOT_DO_THIS_WHILE_FOLLOWING);
            return false;
        }
        return true;
    }

    public static boolean canStartPartyEvent(Party party, Player initiator) {
        if (MicetPvP.getInstance().getPartyHandler().getParty(initiator) != party
                || !party.isLeader(initiator.getUniqueId())) {
            MenuText.send(initiator, "event.party-only-leader");
            return false;
        }
        if (isInQueue(party)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }
        if (isInTournament(party)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILST_IN_TOURNAMENT);
            return false;
        }
        List<String> busy = new ArrayList<>();
        for (UUID memberUuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(memberUuid);
            if (member == null || !member.isOnline()) {
                continue;
            }
            if (!isInLobby(member) || isInQueue(member) || isInAnyEvent(member)
                    || eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().hasPendingParticipant(memberUuid, null)) {
                busy.add(member.getName());
            }
        }
        if (!busy.isEmpty()) {
            MenuText.send(initiator, "event.party-members-busy", String.join(", ", busy));
            return false;
        }
        return true;
    }

    private static boolean canStartPartyGame(Party party, Player initiator) {
        if (MicetPvP.getInstance().getPartyHandler().getParty(initiator) != party
                || !party.isLeader(initiator.getUniqueId())) {
            initiator.sendMessage(ChatColor.RED + "Only the current party leader can start this game.");
            return false;
        }
        for (UUID uuid : party.getMembers()) {
            if (eu.bcz.micetpvp.Micet.botduel.BotDuelHandler.getInstance().hasPendingParticipant(uuid, null)) {
                initiator.sendMessage(ChatColor.RED + "A party member has a pending bot request.");
                return false;
            }
        }
        if (party.getMembers().size() < 2) {
            initiator.sendMessage(ChatColor.RED + "You need at least two party members to start a party game.");
            return false;
        }

        if (isInQueue(party)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILE_QUEUED);
            return false;
        }

        if (!isInLobby(initiator)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILE_NOT_IN_LOBBY);
            return false;
        }

        if (isInTournament(party)) {
            initiator.sendMessage(CANNOT_DO_THIS_WHILST_IN_TOURNAMENT);
            return false;
        }

        return arePartyMembersFreeForMatch(party, initiator);
    }

    private static boolean arePartyMembersFreeForMatch(Party party, Player initiator) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        List<String> busyMemberNames = new ArrayList<>();

        for (UUID memberUuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(memberUuid);
            if (member == null || !member.isOnline()) {
                continue;
            }

            Match match = matchHandler.getMatchPlayingOrSpectating(member);
            if (match != null
                    && match.getState() != MatchState.ENDING
                    && match.getState() != MatchState.TERMINATED) {
                busyMemberNames.add(member.getName());
            }
        }

        if (busyMemberNames.isEmpty()) {
            return true;
        }

        String names = String.join(ChatColor.RED + ", " + ChatColor.YELLOW, busyMemberNames);
        initiator.sendMessage(ChatColor.RED + "Party game cannot start because these members are currently "
                + "playing or spectating a match: " + ChatColor.YELLOW + names + ChatColor.RED + ".");
        initiator.sendMessage(ChatColor.RED + "They must leave their current match before you try again.");
        return false;
    }

    private static boolean getSetting(Player player, Setting setting) {
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        return settingHandler.getSetting(player, setting);
    }

    private static boolean isInParty(Player player) {
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        return partyHandler.hasParty(player);
    }

    private static boolean isInQueue(Player player) {
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();
        return queueHandler.isQueued(player.getUniqueId());
    }

    private static boolean isInQueue(Party party) {
        QueueHandler queueHandler = MicetPvP.getInstance().getQueueHandler();
        return queueHandler.isQueued(party);
    }

    private boolean isInMatch(Player player) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        return matchHandler.isPlayingMatch(player);
    }

    private boolean isInLobby(Player player) {
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();
        return lobbyHandler.isInLobby(player);
    }

    private boolean isFollowingSomeone(Player player) {
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        return followHandler.getFollowing(player).isPresent();
    }

    private static boolean isInTournament(Party party) {
        EventManager eventManager = MicetPvP.getInstance().getEventManager();
        return eventManager != null && eventManager.isInAnyEvent(party);
    }

    private static boolean isInAnyEvent(Player player) {
        EventManager eventManager = MicetPvP.getInstance().getEventManager();
        return player != null && eventManager != null && eventManager.isInAnyEvent(player.getUniqueId());
    }

    private static boolean isInEventArena(Player player) {
        EventManager eventManager = MicetPvP.getInstance().getEventManager();
        return player != null && eventManager != null && eventManager.isInEventArena(player);
    }

    private boolean isInSilentMode(Player player) {
        return player.hasMetadata("ModMode");
    }

    /**
     * Checks if the player is in a match that is in ENDING state.
     * This allows rematch functionality during the match end phase.
     */
    private static boolean isInEndingMatch(Player player) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(player);
        return match != null && match.getState() == MatchState.ENDING;
    }

}
