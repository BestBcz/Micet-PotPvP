package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;

/**
 * Last Man Standing (LMS) event mode: multi-spawn FFA/2v2 survival with configurable kits.
 */
public final class LmsMode extends AbstractSurvivalMode {

    @Override
    public EventType getType() {
        return EventType.LMS;
    }

    @Override
    protected boolean healKillerOnKill() {
        return true;
    }

    @Override
    protected void onSurvivalCombatBegin(EventSession session) {
        KitType kit = session.getOptions().resolveKitType();
        if (kit == null) {
            return;
        }
        for (EventTeam team : teams) {
            for (Player player : team.getOnlinePlayers()) {
                player.setHealth(player.getMaxHealth());
                player.setFoodLevel(20);
                player.getInventory().setArmorContents(cloneItems(kit.getDefaultArmor()));
                player.getInventory().setContents(cloneItems(kit.getDefaultInventory()));
                player.updateInventory();
            }
        }
    }

    @Override
    protected void filterDeathDrops(EventSession session, PlayerDeathEvent event) {
        Iterator<ItemStack> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack item = it.next();
            if (item == null || item.getType() != Material.POTION) {
                it.remove();
            }
        }
    }

    @Override
    public boolean allowsSoupHealing(EventSession session, Player player) {
        if (session.getState() != EventState.RUNNING || session.isSpectator(player.getUniqueId())) {
            return false;
        }
        KitType kit = session.getOptions().resolveKitType();
        if (kit == null || kit.getHealingMethod() != HealingMethod.SOUP) {
            return false;
        }
        EventTeam team = getTeam(player.getUniqueId());
        return team != null && team.isFighting() && !team.isEliminated(player.getUniqueId());
    }

    @Override
    public void onDropItem(EventSession session, PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (session.getState() != EventState.RUNNING || session.isSpectator(player.getUniqueId())) {
            return;
        }
        EventTeam team = getTeam(player.getUniqueId());
        if (team != null && team.isFighting() && !team.isEliminated(player.getUniqueId())) {
            event.setCancelled(false);
            event.getItemDrop().remove();
        }
    }

    @Override
    public void onInventoryClick(EventSession session, InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (event.getClick() != ClickType.DROP
                || session.getState() != EventState.RUNNING
                || session.isSpectator(player.getUniqueId())) {
            return;
        }
        EventTeam team = getTeam(player.getUniqueId());
        if (team == null || !team.isFighting() || team.isEliminated(player.getUniqueId())) {
            return;
        }
        if (event.getClickedInventory() != null && event.getClickedInventory().equals(player.getInventory())) {
            ItemStack item = event.getCurrentItem();
            if (item != null && item.getType() != Material.AIR) {
                if (item.getAmount() > 1) {
                    item.setAmount(item.getAmount() - 1);
                } else {
                    event.getClickedInventory().setItem(event.getSlot(), new ItemStack(Material.AIR));
                }
                event.setCancelled(true);
            }
        }
    }

    private static ItemStack[] cloneItems(ItemStack[] items) {
        if (items == null) {
            return new ItemStack[0];
        }
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            copy[i] = items[i] == null ? null : items[i].clone();
        }
        return copy;
    }
}
