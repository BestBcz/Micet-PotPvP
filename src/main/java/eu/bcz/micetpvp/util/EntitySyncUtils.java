package eu.bcz.micetpvp.util;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import net.frozenorb.qlib.tab.TabUtils;
import net.minecraft.server.v1_7_R4.EntityTracker;
import net.minecraft.server.v1_7_R4.EntityTrackerEntry;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityTeleport;
import net.minecraft.server.v1_7_R4.PacketPlayOutPlayerInfo;
import net.minecraft.server.v1_7_R4.WorldServer;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class EntitySyncUtils {

    public static void repairMatchParticipants(Match match) {
        repairMatchParticipants(match, false, false);
    }

    /** All 1.8 viewers, including spectators; bot participants remain valid targets. */
    public static void repairMatchModernViewers(Match match) {
        repairMatchParticipants(match, true, false);
    }

    public static void repairMatchLegacyParticipants(Match match) {
        repairMatchParticipants(match, false, true);
    }

    private static void repairMatchParticipants(Match match, boolean modernViewers, boolean legacyOnly) {
        if (match == null) {
            return;
        }

        List<Player> participants = match.getTeams().stream()
                .flatMap(team -> team.getAliveMembers().stream())
                .map(Bukkit::getPlayer)
                .filter(Objects::nonNull)
                .filter(Player::isOnline)
                .filter(player -> !player.isDead())
                .filter(player -> !match.isSpectator(player.getUniqueId()))
                .filter(player -> match.getTeam(player.getUniqueId()) != null)
                .collect(Collectors.toList());

        Iterable<? extends Player> viewers = modernViewers ? Bukkit.getOnlinePlayers() : participants;
        for (Player viewer : viewers) {
            if (modernViewers && !TabUtils.is18(viewer)) continue;
            if (legacyOnly && TabUtils.is18(viewer)) continue;
            for (Player target : participants) {
                repairViewerTarget(viewer, target);
            }
        }
    }

    /**
     * Rebuilds one participant for every player currently viewing the match.
     * This is used after a temporary spectator returns to play: while hidden,
     * the entity tracker's cached coordinates may be far from the respawn point.
     */
    public static void repairMatchTarget(Match match, Player target) {
        if (match == null || target == null || !target.isOnline() || target.isDead()
                || match.isSpectator(target.getUniqueId()) || match.getTeam(target.getUniqueId()) == null) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (viewer != target && matchHandler.getMatchPlayingOrSpectating(viewer) == match) {
                repairViewerTarget(viewer, target);
            }
        }
    }

    public static void repairViewerTarget(Player viewer, Player target) {
        if (!shouldRepair(viewer, target)) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(viewer);
        if (match == null || match != matchHandler.getMatchPlayingOrSpectating(target)) {
            return;
        }

        CraftPlayer craftViewer = (CraftPlayer) viewer;
        CraftPlayer craftTarget = (CraftPlayer) target;
        EntityPlayer viewerHandle = craftViewer.getHandle();
        EntityPlayer targetHandle = craftTarget.getHandle();

        if (viewerHandle.playerConnection == null || targetHandle.playerConnection == null) {
            return;
        }

        if (match.isSpectator(target.getUniqueId())) {
            return;
        }

        if ((!match.isSpectator(viewer.getUniqueId()) && match.getTeam(viewer.getUniqueId()) == null)
                || match.getTeam(target.getUniqueId()) == null) {
            return;
        }

        if (!viewer.canSee(target)) {
            viewer.showPlayerEntityOnly(target);
        }

        // Entity repair must not reveal players still hidden by staff vanish.
        if (!viewer.canSee(target)) {
            return;
        }

        WorldServer worldServer = (WorldServer) targetHandle.world;
        EntityTracker tracker = worldServer.tracker;
        EntityTrackerEntry entry = (EntityTrackerEntry) tracker.trackedEntities.get(targetHandle.getId());

        if (entry == null) {
            return;
        }

        if (MicetPvP.getInstance().getConfig().getBoolean("Tablist.DebugEntitySync", false)) {
            MicetPvP.getInstance().getLogger().info("[TabEntitySync] viewer=" + viewer.getUniqueId()
                    + " target=" + target.getUniqueId() + " action=entity-rebuild match=" + match.getState());
        }

        entry.clear(viewerHandle);
        viewerHandle.playerConnection.sendPacket(PacketPlayOutPlayerInfo.addPlayer(targetHandle));
        viewerHandle.playerConnection.sendPacket(PacketPlayOutPlayerInfo.updateDisplayName(targetHandle));
        entry.updatePlayer(viewerHandle);
        viewerHandle.playerConnection.sendPacket(new PacketPlayOutEntityTeleport(targetHandle));
    }

    private static boolean shouldRepair(Player viewer, Player target) {
        return viewer != null
                && target != null
                && viewer != target
                && viewer.isOnline()
                && target.isOnline()
                && !viewer.isDead()
                && !target.isDead()
                && viewer.getWorld() == target.getWorld();
    }
}
