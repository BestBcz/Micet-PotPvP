package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.nametag.MicetPvPNametagProvider;
import eu.bcz.micetpvp.util.LegacyFeedback;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.Set;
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
        broadcastMessage(match, killed, killer, finalKill);
        if (match.isScoreElimination(killed)) return;

        EntityDamageEvent damage = killed.getLastDamageCause();
        EntityDamageEvent.DamageCause cause = damage == null ? null : damage.getCause();
        boolean fell = match.isHandlingVoidFall(killed) || cause == EntityDamageEvent.DamageCause.VOID
                || cause == EntityDamageEvent.DamageCause.FALL;
        if (fell || shouldPlayOrb(match, finalKill, damage, killer)) {
            playDeathOrb(match, killed, killer, fell);
        }
    }

    static void broadcastMessage(Match match, Player killed, Player killer, boolean finalKill) {
        String suffix = finalKill ? ChatColor.AQUA.toString() + ChatColor.BOLD + " FINAL KILL!!" : "";

        boolean showKiller = killer != null && !match.isSpectator(killer.getUniqueId());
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
        }
    }

    static boolean shouldPlayOrb(Match match, boolean finalKill, EntityDamageEvent damage, Player killer) {
        // The victim's last available respawn may already have been deducted in Emerald Rush.
        if (!finalKill && (match.getBedFightData() != null || match.getFireballFightData() != null
                || match.getEmeraldRushData() != null)) {
            return true;
        }

        // A previous hit can still earn credit for an environmental death.
        if (damage instanceof EntityDamageByEntityEvent hit) {
            return PlayerUtils.getDamageSource(hit.getDamager()) == null
                    && !(hit.getDamager() instanceof TNTPrimed tnt && tnt.getSource() instanceof Player);
        }
        return damage != null || killer == null;
    }

    static void playDeathOrb(Match match, Player victim, Player killer, boolean fell) {
        if (match.getState() != MatchState.IN_PROGRESS) return;
        MatchTeam team = match.getTeam(victim.getUniqueId());
        if (team == null || match.isSpectator(victim.getUniqueId())) return;

        LegacyFeedback.playOrb(victim);
        UUID credited = killer == null ? null : killer.getUniqueId();
        for (UUID id : orbOpponents(match, team, credited, fell)) {
            Player opponent = Bukkit.getPlayer(id);
            if (opponent != null && !match.isSpectator(id)) {
                LegacyFeedback.playOrb(opponent);
            }
        }
    }

    static Set<UUID> orbOpponents(Match match, MatchTeam victimTeam, UUID credited, boolean fell) {
        MatchTeam killerTeam = credited == null ? null : match.getTeam(credited);
        if (killerTeam != null && killerTeam != victimTeam) return Set.of(credited);
        if (!fell) return Set.of();

        // Sound only. A fall with no credit must not award a kill or name a random FFA player.
        MatchTeam opponents = null;
        for (MatchTeam team : match.getTeams()) {
            if (team == victimTeam || team.getAliveMembers().isEmpty()) continue;
            if (opponents != null) return Set.of();
            opponents = team;
        }
        return opponents == null ? Set.of() : opponents.getAliveMembers();
    }
}
