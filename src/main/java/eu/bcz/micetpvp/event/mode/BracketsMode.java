package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.event.EventState;
import eu.bcz.micetpvp.event.EventTeam;
import eu.bcz.micetpvp.event.EventType;
import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.kittype.KitType;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.Potion;

import java.util.ArrayList;
import java.util.List;

/**
 * Brackets event mode: sequential 1v1 / 2v2 kit fights on a dedicated arena.
 * Strictly isolated from SumoMode so fall checks never bleed across modes.
 */
public final class BracketsMode extends AbstractBracketMode {

    @Override
    public EventType getType() {
        return EventType.BRACKETS;
    }

    @Override
    protected void applyFightKit(EventSession session, Player player) {
        KitType kit = session.getOptions().resolveKitType();
        if (kit == null) {
            return;
        }
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.getInventory().setArmorContents(cloneArray(kit.getDefaultArmor()));

        ItemStack[] raw = kit.getDefaultInventory();
        int hotbarLen = Math.min(9, raw.length);
        List<ItemStack> items = new ArrayList<>(hotbarLen);
        for (int i = 0; i < hotbarLen; i++) {
            items.add(raw[i] == null ? null : raw[i].clone());
        }
        while (items.size() < 9) {
            items.add(null);
        }

        ItemStack filler = items.get(3);
        if (filler != null && filler.getType() != Material.POTION && filler.getType() != Material.MUSHROOM_SOUP) {
            filler = new ItemStack(Material.AIR);
        }

        for (int i = 0; i < items.size(); i++) {
            ItemStack item = items.get(i);
            if (item == null) {
                continue;
            }
            if (item.getType() == Material.ENDER_PEARL) {
                items.set(i, filler == null ? null : filler.clone());
                continue;
            }
            if (item.getType() == Material.POTION) {
                try {
                    Potion potion = Potion.fromItemStack(item);
                    if (!potion.isSplash()) {
                        potion.apply(player);
                        items.set(i, filler == null ? null : filler.clone());
                    }
                } catch (IllegalArgumentException ignored) {
                    // Non-standard water/custom bottle; leave untouched.
                }
                continue;
            }
            if (item.getType().isEdible()
                    && item.getType() != Material.MUSHROOM_SOUP
                    && item.getType() != Material.GOLDEN_APPLE) {
                items.set(i, filler == null ? null : filler.clone());
            }
        }

        player.getInventory().setContents(items.toArray(new ItemStack[0]));
        if (player.getInventory().contains(Material.BOW) && !player.getInventory().contains(Material.ARROW)) {
            player.getInventory().setItem(17, new ItemStack(Material.ARROW, 10));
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
    public void onDamage(EventSession session, EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        if (session.isSpectator(victim.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (session.getState() != EventState.RUNNING) {
            event.setCancelled(true);
            return;
        }
        EventTeam team = getTeam(victim.getUniqueId());
        if (team == null || !team.isFighting() || team.isEliminated(victim.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (!(event instanceof EntityDamageByEntityEvent)) {
            event.setCancelled(false);
        }
    }

    @Override
    public void onDamageByEntity(EventSession session, EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        if (session.isSpectator(victim.getUniqueId()) || session.getState() != EventState.RUNNING) {
            event.setCancelled(true);
            return;
        }
        EventTeam victimTeam = getTeam(victim.getUniqueId());
        Player damager = PlayerUtils.getDamageSource(event.getDamager());
        if (victimTeam == null || !victimTeam.isFighting() || victimTeam.isEliminated(victim.getUniqueId())
                || damager == null || session.isSpectator(damager.getUniqueId())
                || victimTeam.contains(damager.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        EventTeam damagerTeam = getTeam(damager.getUniqueId());
        if (damagerTeam != null && damagerTeam.isFighting() && !damagerTeam.isEliminated(damager.getUniqueId())) {
            event.setCancelled(false);
        } else {
            event.setCancelled(true);
        }
    }

    @Override
    public void onDeath(EventSession session, PlayerDeathEvent event) {
        Player victim = event.getEntity();
        EventTeam team = getTeam(victim.getUniqueId());
        event.getDrops().clear();
        if (team == null || !team.isFighting()) {
            return;
        }
        team.markEliminated(victim.getUniqueId());
        if (team.isFinished()) {
            victim.setHealth(victim.getMaxHealth());
            checkRoundOutcome(session);
        } else if (session.getManager().getPlugin() != null) {
            session.trackTask(Bukkit.getScheduler().runTaskLater(session.getManager().getPlugin(), () -> {
                if (victim.isOnline() && session.getState() != EventState.ENDED) {
                    victim.spigot().respawn();
                    session.moveToSpectator(victim, false);
                }
            }, 2L));
        }
    }

    @Override
    public void onFoodChange(EventSession session, FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        EventTeam team = getTeam(event.getEntity().getUniqueId());
        if (team == null || !team.isFighting()) {
            event.setFoodLevel(20);
            event.setCancelled(true);
        }
    }

    private static ItemStack[] cloneArray(ItemStack[] source) {
        if (source == null) {
            return new ItemStack[0];
        }
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i] == null ? null : source[i].clone();
        }
        return copy;
    }
}
