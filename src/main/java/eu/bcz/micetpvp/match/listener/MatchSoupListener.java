package eu.bcz.micetpvp.match.listener;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public final class MatchSoupListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    // no ignoreCancelled = true because right click on air
    // events are by default cancelled (wtf Bukkit)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!event.hasItem() || event.getItem().getType() != Material.MUSHROOM_SOUP || !event.getAction().name().contains("RIGHT_")) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Player player = event.getPlayer();
        Match match = matchHandler.getMatchPlaying(player);
        EventManager eventManager = MicetPvP.getInstance().getEventManager();
        EventSession eventSession = eventManager == null ? null : eventManager.getSession(player);

        boolean allowedInEvent = eventSession != null
                && eventSession.isOccupyingArena()
                && eventSession.getMode().allowsSoupHealing(eventSession, player);
        boolean allowedInMatch = match != null && match.getKitType().getHealingMethod() == HealingMethod.SOUP;

        if ((allowedInEvent || allowedInMatch) && player.getHealth() <= 19) {
            double current = player.getHealth();
            double max = player.getMaxHealth();

            player.getItemInHand().setType(Material.BOWL);
            player.setHealth(Math.min(max, current + 7D));
        }
    }

    @EventHandler
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (event.getEntityType() != EntityType.PLAYER) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlaying((Player) event.getEntity());

        if (match != null && match.getKitType() != null
                && (match.getKitType().getHealingMethod() == HealingMethod.SOUP
                        || match.getKitType().isNoHunger()
                        || (match.getState() == MatchState.IN_PROGRESS
                                && "SUMO".equalsIgnoreCase(match.getKitType().getId())))) {
            event.setFoodLevel(20);
        }
    }

}
