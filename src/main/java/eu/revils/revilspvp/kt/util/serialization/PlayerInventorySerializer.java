package eu.revils.revilspvp.kt.util.serialization;

import com.mongodb.BasicDBObject;
import eu.bcz.micetpvp.MicetPvP;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

public final class PlayerInventorySerializer {
    private PlayerInventorySerializer() {}

    public static String serialize(Player player) {
        return MicetPvP.plainGson.toJson(new PlayerInventoryWrapper(player));
    }

    public static PlayerInventoryWrapper deserialize(String json) {
        return MicetPvP.plainGson.fromJson(json, PlayerInventoryWrapper.class);
    }

    public static BasicDBObject getInsertableObject(Player player) {
        return BasicDBObject.parse(serialize(player));
    }

    @Getter
    public static final class PlayerInventoryWrapper {
        private final PotionEffect[] effects;
        private final ItemStack[] contents;
        private final ItemStack[] armor;
        private final double health;
        private final int hunger;

        public PlayerInventoryWrapper(Player player) {
            contents = normalize(player.getInventory().getContents());
            armor = normalize(player.getInventory().getArmorContents());
            effects = player.getActivePotionEffects().toArray(new PotionEffect[0]);
            health = player.getHealth();
            hunger = player.getFoodLevel();
        }

        private static ItemStack[] normalize(ItemStack[] items) {
            ItemStack[] copy = items.clone();
            for (int i = 0; i < copy.length; i++) {
                if (copy[i] == null) copy[i] = new ItemStack(Material.AIR, 0, (short) 0);
            }
            return copy;
        }

        public void apply(Player player) {
            player.getInventory().setContents(contents);
            player.getInventory().setArmorContents(armor);
            for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
            for (PotionEffect effect : effects) player.addPotionEffect(effect);
        }
    }
}
