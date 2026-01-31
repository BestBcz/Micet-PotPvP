package eu.revils.revilspvp.match.listener;

import java.util.Objects;

import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.event.MatchStartEvent;
import eu.revils.revilspvp.util.PatchedPlayerUtils;
import net.hylist.profile.KnockbackProfile;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.spigotmc.SpigotConfig;

public class MatchComboListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStart(MatchStartEvent event) {
        Match match = event.getMatch();

        if (match.getKitType().getKnockbackProfile() != null && !match.getKitType().getKnockbackProfile().isEmpty()) {
            return;
        }

        KnockbackProfile knockbackProfile = match.getKitType().getId().contains("COMBO")
                ? SpigotConfig.knockbackManager.getProfileByName("Combo")
                : match.getKitType().getId().contains("SUMO") ? SpigotConfig.knockbackManager.getProfileByName("Sumo")
                        : match.getKitType().getId().contains("BUILDUHC")
                                ? SpigotConfig.knockbackManager.getProfileByName("BuildUHC")
                                : SpigotConfig.knockbackManager.getProfileByName("Default");
        match.getTeams().forEach(team -> team.getAliveMembers().stream().map(Bukkit::getPlayer).filter(Objects::nonNull)
                .forEach(p -> PatchedPlayerUtils.setKnockbackProfile(p, knockbackProfile)));

        int noDamageTicks = match.getKitType().getId().contains("COMBO") ? 3 : 20;
        match.getTeams().forEach(team -> team.getAliveMembers().stream().map(Bukkit::getPlayer).filter(Objects::nonNull)
                .forEach(p -> p.setMaximumNoDamageTicks(noDamageTicks)));
    }
}