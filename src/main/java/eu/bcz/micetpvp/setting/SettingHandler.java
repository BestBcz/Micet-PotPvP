package eu.bcz.micetpvp.setting;

import com.google.common.collect.ImmutableMap;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.setting.listener.SettingLoadListener;
import eu.bcz.micetpvp.setting.repository.MongoSettingRepository;
import eu.bcz.micetpvp.setting.repository.SettingRepository;
import eu.bcz.micetpvp.setting.event.SettingUpdateEvent;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SettingHandler {

    // we previously had a PlayerSettings class which acted as a type alias for
    // a Map<Setting, Boolean> but the client interface is ultimately the same and
    // this is slightly easier for us to work with
    private final Map<UUID, Map<Setting, Boolean>> settingsData = new ConcurrentHashMap<>();
    private final SettingRepository settingRepository;

    public SettingHandler() {
        Bukkit.getPluginManager().registerEvents(new SettingLoadListener(), MicetPvP.getInstance());

        MongoSettingRepository mongoSettingRepository = new MongoSettingRepository();
        settingRepository = mongoSettingRepository;

        try {
            long migratedPlayers = mongoSettingRepository.migrateTournamentMessagesDefaultOff();
            if (migratedPlayers >= 0L) {
                MicetPvP.getInstance().getLogger().info("Disabled tournament messages for "
                        + migratedPlayers + " existing player setting records.");
            }
        } catch (IOException ex) {
            MicetPvP.getInstance().getLogger().severe("Failed to disable tournament messages for existing players.");
            ex.printStackTrace();
        }
    }

    /**
     * Retrieves the value of a setting for the player provided, falling back to the
     * setting's default value if the player hasn't updated the setting or the player's
     * settings failed to load.
     *
     * @param player The player to look up settings for
     * @param setting The Setting to look up the value of
     * @return If the setting is, after considered defaults and player customizations, enabled.
     */
    public boolean getSetting(Player player, Setting setting) {
        if (player == null) {
            return setting.getDefaultValue();
        }
        Map<Setting, Boolean> playerSettings = settingsData.getOrDefault(player.getUniqueId(), ImmutableMap.of());
        return playerSettings.getOrDefault(setting, setting.getDefaultValue());
    }

    /**
     * Updates the value of a setting for the player provided. Automatically handles
     * calling {@link SettingUpdateEvent}s and saving the changes in a database.
     *
     * @param player The player to update settings for
     * @param setting The Setting to update the value of
     * @param enabled If the setting should be enabled
     */
    public void updateSetting(Player player, Setting setting, boolean enabled) {
        Map<Setting, Boolean> playerSettings = settingsData.computeIfAbsent(player.getUniqueId(), i -> new HashMap<>());
        playerSettings.put(setting, enabled);

        Bukkit.getScheduler().runTaskAsynchronously(MicetPvP.getInstance(), () -> {
            try {
                settingRepository.saveSettings(player.getUniqueId(), playerSettings);
            } catch (IOException ex) {
                // just log, nothing else to do.
                ex.printStackTrace();
            }
        });

        Bukkit.getPluginManager().callEvent(new SettingUpdateEvent(player, setting, enabled));
    }

    public void loadSettings(UUID playerUuid) {
        if (eu.bcz.micetpvp.Micet.botduel.BotStoragePolicy.isBot(playerUuid)) {
            settingsData.remove(playerUuid);
            return; // getSetting already supplies defaults; denied logins need no cache entry.
        }
        Map<Setting, Boolean> playerSettings;

        try {
            playerSettings = new ConcurrentHashMap<>(settingRepository.loadSettings(playerUuid));
        } catch (IOException ex) {
            // just print + return an empty map, this will cause us
            // to fall back to default values.
            ex.printStackTrace();
            playerSettings = new ConcurrentHashMap<>();
        }

        settingsData.put(playerUuid, playerSettings);
    }

    public void unloadSettings(Player player) {
        settingsData.remove(player.getUniqueId());
    }

}
