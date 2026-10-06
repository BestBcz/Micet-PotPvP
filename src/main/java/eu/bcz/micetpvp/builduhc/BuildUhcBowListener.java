package eu.bcz.micetpvp.builduhc;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.Match;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;

public final class BuildUhcBowListener implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.isCancelled() || !(event.getEntity() instanceof Player)
                || !(event.getProjectile() instanceof Arrow)) return;
        Player shooter = (Player) event.getEntity();
        Arrow arrow = (Arrow) event.getProjectile();
        org.bukkit.projectiles.ProjectileSource owner = arrow.getShooter();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(shooter);
        arrow.spigot().setSelfBoostEnabled(owner instanceof Player
                && shooter.getUniqueId().equals(((Player) owner).getUniqueId())
                && BuildUhcRules.allowsSelfArrow(match, shooter.getUniqueId(), shooter.getUniqueId()));
    }
}
