package eu.revils.revilspvp.util;

import eu.revils.revilspvp.RevilsPvP;
import net.hylist.profile.KnockbackProfile;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

// we mess with fly mode in RevilsPvP, so we need to reset that with PlayerUtils (in qLib)
// unfortunately, that class doesn't reset fly mode - and plugins like qHub, which use doublejump
// (implemented with fly mode if you're not familiar) have already started using that method.
public class PatchedPlayerUtils {

    public static void resetInventory(Player player) {
        resetInventory(player, null);
    }

    public static void resetInventory(Player player, GameMode gameMode) {
        resetInventory(player, gameMode, false);
    }

    public static void resetInventory(Player player, GameMode gameMode, boolean skipInvReset) {
        player.setHealth(player.getMaxHealth());
        player.setFallDistance(0F);
        player.setFoodLevel(20);
        player.setSaturation(10F);
        player.setLevel(0);
        player.setExp(0F);

        if (!skipInvReset) {
            player.getInventory().clear();
            player.getInventory().setArmorContents(null);
        }

        player.setFireTicks(0);

        for (PotionEffect potionEffect : player.getActivePotionEffects()) {
            player.removePotionEffect(potionEffect.getType());
        }

        if (gameMode != null && player.getGameMode() != gameMode) {
            player.setGameMode(gameMode);
        }

        player.setAllowFlight(false);
        player.setFlying(false);
    }

    public static List<String> mapToNames(Collection<UUID> uuids) {
        return uuids.stream().map(RevilsPvP.getInstance().uuidCache::name).collect(Collectors.toList());
    }

    public static String getFormattedName(UUID uuid) {
        return RevilsPvP.getInstance().getUuidCache().name(uuid);
    }

    public static void setKnockbackProfile(Player player, KnockbackProfile profile) {
        if (profile == null) {
            // handle null case if necessary, e.g., reset to default
            try {
                // Try finding method by name that takes an interface or Object
                for (Method method : player.getClass().getMethods()) {
                    if (method.getName().equals("setKbProfile") && method.getParameterTypes().length == 1) {
                        method.invoke(player, (Object) null);
                        return;
                    }
                }
            } catch (Exception e) {
                // ignore
            }
            return;
        }

        try {
            // Logic to handle potential package mismatch: net.hylist.profile vs
            // net.hylist.knockback

            // 1. Try invoking directly via reflection searching for method name and 1
            // parameter
            // This bypasses the strict type check of getMethod(name, parameterTypes) if we
            // just iterate
            for (Method method : player.getClass().getMethods()) {
                if (method.getName().equals("setKbProfile") && method.getParameterTypes().length == 1) {
                    // We invoke it. If the runtime types are compatible (or if Java's loose
                    // coupling allows it via reflection on interface implementation), it works.
                    // If parameter types are strictly different classes, this invocation MIGHT fail
                    // with argument type mismatch.

                    // However, if the object 'profile' actually implements the interface the method
                    // expects, it will work.
                    // The issue reported was "incompatible types" at COMPILE time.
                    method.invoke(player, profile);
                    return;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}