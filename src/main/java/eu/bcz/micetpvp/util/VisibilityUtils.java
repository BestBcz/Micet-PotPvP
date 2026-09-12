package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.follow.FollowHandler;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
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

    private static boolean shouldSeePlayer(Player viewer, Player target) {
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        FollowHandler followHandler = MicetPvP.getInstance().getFollowHandler();
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

        Match targetMatch = matchHandler.getMatchPlayingOrSpectating(target);

        if (targetMatch == null) {
            // we're not in a match so we hide other players based on their party/match
            Party targetParty = partyHandler.getParty(target);
            Optional<UUID> following = followHandler.getFollowing(viewer);

            boolean viewerPlayerInLobby = lobbyHandler.isInLobby(viewer);
            boolean viewerPlayingMatch = matchHandler.isPlayingOrSpectatingMatch(viewer);
            boolean viewerSameParty = targetParty != null && targetParty.isMember(viewer.getUniqueId());
            boolean viewerFollowingTarget = following.isPresent() && following.get().equals(target.getUniqueId());

            return viewerPlayerInLobby || viewerPlayingMatch || viewerSameParty || viewerFollowingTarget;
        } else {
            // we're in a match so we only hide other spectators (if our settings say so)
            boolean targetIsSpectator = targetMatch.isSpectator(target.getUniqueId());
            boolean viewerSpecSetting = settingHandler.getSetting(viewer, Setting.VIEW_OTHER_SPECTATORS);
            boolean viewerIsSpectator = matchHandler.isSpectatingMatch(viewer);

            return !targetIsSpectator || (viewerSpecSetting && viewerIsSpectator && !target.hasMetadata("ModMode"));
        }
    }

}
