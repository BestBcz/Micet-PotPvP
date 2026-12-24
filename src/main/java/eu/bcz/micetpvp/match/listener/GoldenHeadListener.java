package eu.bcz.micetpvp.match.listener;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class GoldenHeadListener implements Listener {

    private static final int HEALING_POINTS = 8; // half hearts, so 4 hearts

    @EventHandler
    public void onItemConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();

        ItemStack item = event.getItem();

        if (matches(item)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, HEALING_POINTS * 25, 1), true);
        }
    }

    public static boolean matches(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_APPLE || !item.hasItemMeta()) {
            return false;
        }
        if (!item.getItemMeta().hasDisplayName()) {
            return false;
        }
        String stripped = ChatColor.stripColor(item.getItemMeta().getDisplayName());
        return "Golden Head".equalsIgnoreCase(stripped);
    }

}