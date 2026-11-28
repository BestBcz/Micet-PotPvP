package eu.bcz.micetpvp.match.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class SpectateCommand {

    private static final int SPECTATE_COOLDOWN_SECONDS = 2;
    private static final Map<UUID, Long> cooldowns = new HashMap<>();

    @Command(names = { "spectate", "spec" }, permission = "")
    public static void spectate(Player sender, @Param(name = "target") Player target) {
        if (sender == target) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.spectate.self-error"));
            return;
        } else if (cooldowns.containsKey(sender.getUniqueId())
                && cooldowns.get(sender.getUniqueId()) > System.currentTimeMillis()) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.spectate.cooldown"));
            return;
        }

        cooldowns.put(sender.getUniqueId(),
                System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(SPECTATE_COOLDOWN_SECONDS));

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();

        Match targetMatch = matchHandler.getMatchPlayingOrSpectating(target);

        if (targetMatch == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.spectate.target-not-in-match")
                    .replace("<player>", target.getName()));
            return;
        }

        if (targetMatch.getState() == MatchState.ENDING || targetMatch.getState() == MatchState.TERMINATED) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.no-longer-available"));
            return;
        }

        // boolean bypassesSpectating =
        // MicetPvP.getInstance().getTournamentHandler().isInTournament(targetMatch);
        boolean bypassesSpectating = false;

        // only check the seting if the target is actually playing in the match
        if (!bypassesSpectating && (targetMatch.getTeam(target.getUniqueId()) != null
                && !settingHandler.getSetting(target, Setting.ALLOW_SPECTATORS))) {
            if (sender.isOp() || sender.hasPermission("basic.staff")) {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.spectate.bypass-message")
                        .replace("<player>", target.getName()));
            } else {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("match.spectate.no-spectators")
                        .replace("<player>", target.getName()));
                return;
            }
        }

        if ((!sender.isOp() && !sender.hasPermission("basic.staff")) && targetMatch.getTeams().size() == 2
                && !bypassesSpectating) {
            MatchTeam teamA = targetMatch.getTeams().get(0);
            MatchTeam teamB = targetMatch.getTeams().get(1);

            if (teamA.getAllMembers().size() == 1 && teamB.getAllMembers().size() == 1) {
                UUID teamAPlayer = teamA.getFirstMember();
                UUID teamBPlayer = teamB.getFirstMember();

                Player playerA = Bukkit.getPlayer(teamAPlayer);
                Player playerB = Bukkit.getPlayer(teamBPlayer);

                if ((playerA != null && !settingHandler.getSetting(playerA, Setting.ALLOW_SPECTATORS)) ||
                        (playerB != null && !settingHandler.getSetting(playerB, Setting.ALLOW_SPECTATORS))) {
                    sender.sendMessage(
                            MicetPvP.getInstance().getMessageConfig().get("match.spectate.not-all-allowed"));
                    return;
                }
            }
        }

        Player teleportTo = null;

        // /spectate looks up matches being played OR watched by the target,
        // so we can only target them if they're not spectating
        if (!targetMatch.isSpectator(target.getUniqueId())) {
            teleportTo = target;
        }

        if (MicetPvPValidation.canUseSpectateItemIgnoreMatchSpectating(sender)) {
            Match currentlySpectating = matchHandler.getMatchSpectating(sender);

            if (currentlySpectating != null) {
                if (currentlySpectating.equals(targetMatch)) {
                    sender.sendMessage(
                            MicetPvP.getInstance().getMessageConfig().get("match.spectate.already-spectating"));
                    return;
                }

                currentlySpectating.removeSpectator(sender, false);
            }

            targetMatch.addSpectator(sender, teleportTo);
        }
    }

}