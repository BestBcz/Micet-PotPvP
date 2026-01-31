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
                        try {
                            method.invoke(player, (Object) null);
                            return;
                        } catch (Exception e) {
                            // Fallback to NMS/Handle check below if invoke fails (unlikely for null, but
                            // safe)
                        }
                    }
                }

                // If not found on Player, try NMS entity
                try {
                    Method getHandle = player.getClass().getMethod("getHandle");
                    Object entity = getHandle.invoke(player);
                    if (entity != null) {
                        for (Method method : entity.getClass().getMethods()) {
                            if (method.getName().equals("setKbProfile") && method.getParameterTypes().length == 1) {
                                method.invoke(entity, (Object) null);
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            } catch (Exception e) {
                // ignore
            }
            return;
        }

        boolean found = false;
        try {
            // 1. Try on Bukkit Player
            for (Method method : player.getClass().getMethods()) {
                if (method.getName().equals("setKbProfile") && method.getParameterTypes().length == 1) {
                    method.invoke(player, profile);
                    found = true;
                    return;
                }
            }

            // 2. Try on NMS Entity
            if (!found) {
                try {
                    Method getHandle = player.getClass().getMethod("getHandle");
                    Object entity = getHandle.invoke(player);
                    if (entity != null) {
                        for (Method method : entity.getClass().getMethods()) {
                            if (method.getName().equals("setKbProfile") && method.getParameterTypes().length == 1) {
                                method.invoke(entity, profile);
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}