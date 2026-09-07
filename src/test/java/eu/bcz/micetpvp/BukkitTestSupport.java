package eu.bcz.micetpvp;

import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_7_R4.CraftServer;
import java.util.logging.Logger;
import org.objenesis.ObjenesisStd;
import java.lang.reflect.Field;

public final class BukkitTestSupport {
    private BukkitTestSupport() {}
    public static void initialize() {
        if (Bukkit.getServer() != null) return;
        net.minecraft.server.v1_7_R4.DispenserRegistry.b();
        // Keep the actual CraftServer package for the legacy reflection helpers,
        // without booting worlds, network listeners or a production plugin.
        CraftServer server = allocate(CraftServer.class);
        try {
            Field logger = CraftServer.class.getDeclaredField("logger");
            logger.setAccessible(true);
            logger.set(server, Logger.getLogger("BukkitTest"));
            Field instance = Bukkit.class.getDeclaredField("server");
            instance.setAccessible(true);
            instance.set(null, server);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
        for (net.minecraft.server.v1_7_R4.Enchantment enchantment : net.minecraft.server.v1_7_R4.Enchantment.byId) {
            if (enchantment != null && org.bukkit.enchantments.Enchantment.getById(enchantment.id) == null) {
                org.bukkit.enchantments.Enchantment.registerEnchantment(
                        new org.bukkit.craftbukkit.v1_7_R4.enchantments.CraftEnchantment(enchantment));
            }
        }
        for (net.minecraft.server.v1_7_R4.MobEffectList effect : net.minecraft.server.v1_7_R4.MobEffectList.byId) {
            if (effect != null && org.bukkit.potion.PotionEffectType.getById(effect.id) == null) {
                org.bukkit.potion.PotionEffectType.registerPotionEffectType(
                        new org.bukkit.craftbukkit.v1_7_R4.potion.CraftPotionEffectType(effect));
            }
        }
    }

    public static <T> T allocate(Class<T> type) {
        return type.cast(new ObjenesisStd().newInstance(type));
    }

    public static void field(Object target, Class<?> owner, String name, Object value) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
