package eu.bcz.micetpvp.rematch;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.duel.DuelHandler;
import eu.bcz.micetpvp.duel.PlayerDuelInvite;
import eu.bcz.micetpvp.duel.command.AcceptCommand;
import eu.bcz.micetpvp.duel.command.DuelCommand;
import eu.bcz.micetpvp.rematch.listener.RematchGeneralListener;
import eu.bcz.micetpvp.rematch.listener.RematchItemListener;
import eu.bcz.micetpvp.rematch.listener.RematchUnloadListener;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public final class RematchHandler {

    private final static int REMATCH_TIMEOUT_SECONDS = 30;

    // maps the player the potential sender to the rematch they can send (or have sent)
    private final Map<UUID, RematchData> rematches = new ConcurrentHashMap<>();

    public RematchHandler() {
        Bukkit.getPluginManager().registerEvents(new RematchGeneralListener(), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new RematchItemListener(this), MicetPvP.getInstance());
        Bukkit.getPluginManager().registerEvents(new RematchUnloadListener(), MicetPvP.getInstance());

        // remove expired entries
        Bukkit.getScheduler().runTaskTimer(MicetPvP.getInstance(), this::removeExpiredRematches, 20L, 20L);
    }

    void removeExpiredRematches() {
        for (RematchData data : rematches.values()) {
            if (data.isExpired() && rematches.remove(data.getSender(), data)) refresh(data.getSender());
        }
    }

    private void refresh(UUID uuid) {
        if (MicetPvP.getInstance().getPostMatchItemController() != null)
            MicetPvP.getInstance().getPostMatchItemController().refreshLater(uuid);
    }

    public void registerRematches(Match match) {
        // see Match#allowRematches
        if (!match.isAllowRematches() || match.getContext().isPartyReplayable() || match.getContext().isBotMatch()) {
            return;
        }

        List<MatchTeam> teams = match.getTeams();

        if (teams.size() == 2) {
            MatchTeam team1 = teams.get(0);
            MatchTeam team2 = teams.get(1);

            // can only send rematches for 1v1s
            if (team1.getAllMembers().size() != 1 || team2.getAllMembers().size() != 1) {
                return;
            }

            UUID player1Uuid = team1.getFirstMember();
            UUID player2Uuid = team2.getFirstMember();
            KitType kitType = match.getKitType();

            // rematches are mutual
            rematches.put(player1Uuid, new RematchData(player1Uuid, player2Uuid, kitType, REMATCH_TIMEOUT_SECONDS, match.getArena().getSchematic(), match.getMapRange(), match.getContext().getKbSelection(), match.getContext().getBuildUhcMode()));
            rematches.put(player2Uuid, new RematchData(player2Uuid, player1Uuid, kitType, REMATCH_TIMEOUT_SECONDS, match.getArena().getSchematic(), match.getMapRange(), match.getContext().getKbSelection(), match.getContext().getBuildUhcMode()));
            refresh(player1Uuid);
            refresh(player2Uuid);
        }
    }

    public RematchData getRematchData(Player player) {
        RematchData data = rematches.get(player.getUniqueId());
        return data != null && !data.isExpired() ? data : null;
    }

    public static boolean matches(RematchData data, PlayerDuelInvite invite) {
        return data != null && !data.isExpired() && invite != null && !invite.isExpired()
                && ((data.getSender().equals(invite.getSender()) && data.getTarget().equals(invite.getTarget()))
                    || (data.getSender().equals(invite.getTarget()) && data.getTarget().equals(invite.getSender())))
                && data.getKitType().getId().equals(invite.getKitType().getId())
                && Objects.equals(data.getMapRange(), invite.getMapRange())
                && Objects.equals(data.getKbSelection(), invite.getKbSelection())
                && data.getBuildUhcMode() == invite.getBuildUhcMode();
    }

    public RematchButtonState getButtonState(Player player) {
        RematchData data = getRematchData(player);
        Player target = target(data);
        if (target == null) return RematchButtonState.NONE;
        DuelHandler duels = MicetPvP.getInstance().getDuelHandler();
        return state(data, duels.findInvite(player, target), duels.findInvite(target, player));
    }

    private Player target(RematchData data) {
        if (data == null || data.getKitType().isHidden()) return null;
        Player target = Bukkit.getPlayer(data.getTarget());
        return target != null && target.isOnline() ? target : null;
    }

    private static RematchButtonState state(RematchData data, PlayerDuelInvite outgoing, PlayerDuelInvite incoming) {
        if (data.isExpired()) return RematchButtonState.NONE;
        if (matches(data, outgoing)) return RematchButtonState.SENT;
        if (matches(data, incoming)) return RematchButtonState.ACCEPT;
        return RematchButtonState.REQUEST;
    }

    /** All three item variants revalidate here, including a stale item still on the client. */
    public void handleAction(Player player) {
        Match current = MicetPvP.getInstance().getMatchHandler().getMatchPlayingOrSpectating(player);
        if (!player.isOnline()
                || (MicetPvP.getInstance().getEventManager() != null
                    && MicetPvP.getInstance().getEventManager().isInAnyEvent(player.getUniqueId()))
                || MicetPvP.getInstance().getPartyHandler().hasParty(player)
                || (current != null && (current.getState() != MatchState.ENDING
                    || current.getPreviousTeam(player.getUniqueId()) == null))) return;
        RematchData data = getRematchData(player);
        Player target = target(data);
        if (target == null) {
            player.sendMessage(ChatColor.RED + "重赛已失效或对手已离线。");
            refresh(player.getUniqueId());
            return;
        }
        DuelHandler duels = MicetPvP.getInstance().getDuelHandler();
        PlayerDuelInvite outgoing = duels.findInvite(player, target);
        PlayerDuelInvite incoming = duels.findInvite(target, player);
        RematchButtonState state = state(data, outgoing, incoming);
        if (state == RematchButtonState.SENT) {
            player.sendMessage(ChatColor.RED + "You have already sent a rematch request.");
        } else if (state == RematchButtonState.ACCEPT) {
            AcceptCommand.acceptInvite(player, target, incoming);
        } else if (outgoing != null || incoming != null) {
            player.sendMessage(ChatColor.RED + "已有不同配置的对战邀请，请先通过聊天或 /accept 处理，或等待邀请过期。");
        } else if (state == RematchButtonState.REQUEST) {
            DuelCommand.duel(player, target, data.getKitType(), data.getMapRange(),
                    data.getKbSelection(), data.getBuildUhcMode());
        }
        refresh(player.getUniqueId());
        refresh(data.getTarget());
    }

    public void unloadRematchData(Player player) {
        RematchData removed = rematches.remove(player.getUniqueId());

        if (removed != null) {
            // remove opponent's rematch for them too.
            RematchData opposite = rematches.get(removed.getTarget());
            if (opposite != null && opposite.getTarget().equals(removed.getSender()))
                rematches.remove(removed.getTarget(), opposite);

            // attempt to update the target's inventory (to remove the item)
            // we don't need to do this for us as we'll only unload
            // rematch data when we quit.
            refresh(removed.getTarget());
        }
    }

}
