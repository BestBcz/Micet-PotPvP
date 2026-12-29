package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.nametag.MicetPvPNametagProvider;
import eu.bcz.micetpvp.util.LegacyFeedback;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.UUID;

public final class MatchDeathMessageListener implements Listener {

    private static final String NO_KILLER_MESSAGE = ChatColor.translateAlternateColorCodes('&', "%s&7 died.");
    private static final String KILLED_BY_OTHER_MESSAGE = ChatColor.translateAlternateColorCodes('&', "%s&7 killed %s&7.");

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerDeath(PlayerDeathEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying(event.getEntity());

        if (match == null) {
            return;
        }

        Player killed = event.getEntity();
        if (match.isRespawning(killed)) {
            return;
        }
        Player killer = killed.getKiller();
        boolean finalKill = (match.getBedFightData() != null && match.getBedFightData().isFinalDeath(killed))
                || (match.getFireballFightData() != null && match.getFireballFightData().isFinalDeath(killed))
                || (match.getEmeraldRushData() != null && match.getEmeraldRushData().isFinalDeath(killed));

        if (match.getBedFightData() != null) {
            killer = match.getBedFightData().resolveKiller(killed, killer);
        } else if (match.getFireballFightData() != null) {
            killer = match.getFireballFightData().resolveKiller(killed, killer);
        } else if (match.getEmeraldRushData() != null) {
            killer = match.getEmeraldRushData().resolveKiller(killed, killer);
        } else if (match.getBlockFightData() != null) {
            killer = match.getBlockFightData().resolveKiller(killed, killer);
        } else if (match.getSkyWarsData() != null) {
            killer = match.getSkyWarsData().resolveKiller(killed, killer);
        } else if (killer == null) {
            UUID lastDamagerUuid = match.getLastDamagers().get(killed.getUniqueId());
            if (lastDamagerUuid != null) {
                Player lastDamager = Bukkit.getPlayer(lastDamagerUuid);
                if (lastDamager != null && !lastDamager.equals(killed)
                        && match.getPreviousTeam(lastDamagerUuid) != match.getPreviousTeam(killed.getUniqueId())) {
                    killer = lastDamager;
                }
            }
        }

        broadcast(match, killed, killer, finalKill);
    }

    public static void broadcast(Match match, Player killed, Player killer, boolean finalKill) {
        String suffix = finalKill ? ChatColor.AQUA.toString() + ChatColor.BOLD + " FINAL KILL!!" : "";

        boolean showKiller = killer != null && !match.isSpectator(killer.getUniqueId());
        UUID visibleKiller = showKiller ? killer.getUniqueId() : null;
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            UUID onlinePlayerUuid = onlinePlayer.getUniqueId();

            // if this player has no relation to the match skip
            if (match.getTeam(onlinePlayerUuid) == null && !match.isSpectator(onlinePlayerUuid)) {
                continue;
            }

            ChatColor killedNameColor = MicetPvPNametagProvider.getNameColor(killed, onlinePlayer);
            String killedFormattedName = killedNameColor + killed.getName();

            // if the killer died before the player did we just pretend they weren't
            // involved (their name would show up as a spectator, which would be confusing
            // for players)
            if (!showKiller) {
                onlinePlayer.sendMessage(String.format(NO_KILLER_MESSAGE, killedFormattedName) + suffix);
            } else {
                ChatColor killerNameColor = MicetPvPNametagProvider.getNameColor(killer, onlinePlayer);
                String killerFormattedName = killerNameColor + killer.getName();

                onlinePlayer.sendMessage(String.format(KILLED_BY_OTHER_MESSAGE, killerFormattedName, killedFormattedName)
                        + suffix);
            }

            if (shouldPlayOrb(match, finalKill, killed.getUniqueId(), visibleKiller, onlinePlayerUuid)) {
                LegacyFeedback.playOrb(onlinePlayer);
            }
        }
    }

    static boolean shouldPlayOrb(Match match, boolean finalKill, UUID victim, UUID killer, UUID recipient) {
        if (recipient.equals(victim)) {
            // Ordinary eliminations also have finalKill=false. Only these modes grant another life.
            // A real PlayerDeathEvent can be broadcast before the respawn timer is registered.
            return !finalKill && (match.getBedFightData() != null || match.getFireballFightData() != null
                    || match.getEmeraldRushData() != null);
        }
        return recipient.equals(killer)
                && (match.getBlockFightData() == null || !match.getBlockFightData().isResolvingVoidWin());
    }
}
