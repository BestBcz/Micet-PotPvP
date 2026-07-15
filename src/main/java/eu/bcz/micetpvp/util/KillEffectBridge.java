package eu.bcz.micetpvp.util;

import java.lang.reflect.Method;
import java.util.UUID;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Optional bridge to aKilleffect for eliminations which do not produce a
 * PlayerDeathEvent with a Bukkit-attributed killer.
 */
public final class KillEffectBridge {

    private static final String PLUGIN_NAME = "aKilleffect";
    private static final String USER_CLASS_NAME = "com.aynclub.akilleffect.utils.User";
    private static boolean reflectionFailureLogged;

    private KillEffectBridge() {
    }

    public static void play(Player victim, Player killer) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(PLUGIN_NAME);
        if (plugin == null || !plugin.isEnabled() || victim == null || killer == null) {
            return;
        }

        try {
            Class<?> userClass = Class.forName(USER_CLASS_NAME, true, plugin.getClass().getClassLoader());
            Method getUser = userClass.getMethod("getUser", UUID.class);
            Object victimUser = getUser.invoke(null, victim.getUniqueId());
            Object killerUser = getUser.invoke(null, killer.getUniqueId());
            Object effect = userClass.getMethod("getEffectKill").invoke(killerUser);

            if (effect != null) {
                effect.getClass().getMethod("update", userClass, userClass).invoke(effect, victimUser, killerUser);
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            if (!reflectionFailureLogged) {
                reflectionFailureLogged = true;
                MicetPvP.getInstance().getLogger().warning(
                        "Could not play an environmental kill effect through aKilleffect: "
                                + exception.getClass().getSimpleName() + ": " + exception.getMessage());
            }
        }
    }
}
