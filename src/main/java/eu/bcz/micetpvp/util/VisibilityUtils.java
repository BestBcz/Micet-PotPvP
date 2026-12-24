package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class VisibilityUtils {

    public static void updateVisibilityFlicker(Player target) {
        for (Player otherPlayer : Bukkit.getOnlinePlayers()) {
            target.hidePlayerEntityOnly(otherPlayer);
            otherPlayer.hidePlayerEntityOnly(target);
        }

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> updateVisibility(target), 10L);
    }

    public static void updateVisibility(Player target) {
        for (Player otherPlayer : Bukkit.getOnlinePlayers()) {
            if (shouldSeePlayer(otherPlayer, target)) {
                otherPlayer.showPlayerEntityOnly(target);
            } else {
                otherPlayer.hidePlayerEntityOnly(target);
            }

            if (shouldSeePlayer(target, otherPlayer)) {
                target.showPlayerEntityOnly(otherPlayer);
            } else {
                target.hidePlayerEntityOnly(otherPlayer);
            }
        }
    }

    public static boolean shouldSeePlayer(Player viewer, Player target) {
        if (viewer == target) {
            return true;
        }
        MicetPvP plugin = MicetPvP.getInstance();
        SettingHandler settingHandler = plugin.getSettingHandler();
        FollowHandler followHandler = plugin.getFollowHandler();
        PartyHandler partyHandler = plugin.getPartyHandler();
        LobbyHandler lobbyHandler = plugin.getLobbyHandler();
        MatchHandler matchHandler = plugin.getMatchHandler();
        EventManager eventManager = plugin.getEventManager();

        Match targetMatch = matchHandler.getMatchPlayingOrSpectating(target);

        if (targetMatch != null) {
            boolean targetIsSpectator = targetMatch.isSpectator(target.getUniqueId());
            boolean viewerSpecSetting = settingHandler.getSetting(viewer, Setting.VIEW_OTHER_SPECTATORS);
            boolean viewerIsSpectator = matchHandler.isSpectatingMatch(viewer);

            return !targetIsSpectator || (viewerSpecSetting && viewerIsSpectator && !target.hasMetadata("ModMode"));
        }

        EventSession targetEvent = eventManager == null ? null : eventManager.getSession(target);
        if (targetEvent != null && targetEvent.isOccupyingArena()) {
            EventSession viewerEvent = eventManager.getSession(viewer);
            if (viewerEvent != targetEvent) {
                return false;
            }
            boolean targetIsSpectator = targetEvent.isSpectator(target.getUniqueId());
            if (!targetIsSpectator) {
                return true;
            }
            boolean viewerIsSpectator = targetEvent.isSpectator(viewer.getUniqueId());
            boolean viewerSpecSetting = settingHandler.getSetting(viewer, Setting.VIEW_OTHER_SPECTATORS);
            return viewerIsSpectator && viewerSpecSetting && !target.hasMetadata("ModMode");
        }

        EventSession viewerEvent = eventManager == null ? null : eventManager.getSession(viewer);
        if (viewerEvent != null && viewerEvent.isOccupyingArena()) {
            return false;
        }

        Party targetParty = partyHandler.getParty(target);
        Optional<UUID> following = followHandler.getFollowing(viewer);

        boolean viewerPlayerInLobby = lobbyHandler.isInLobby(viewer);
        boolean viewerPlayingMatch = matchHandler.isPlayingOrSpectatingMatch(viewer);
        boolean viewerSameParty = targetParty != null && targetParty.isMember(viewer.getUniqueId());
        boolean viewerFollowingTarget = following.isPresent() && following.get().equals(target.getUniqueId());

        return viewerPlayerInLobby || viewerPlayingMatch || viewerSameParty || viewerFollowingTarget;
    }

}
