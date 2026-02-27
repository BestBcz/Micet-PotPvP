/**
 * Handles accessing, saving, updating, and presentation of player settings.
 *
 * This includes the /settings command, a settings menu, persistence, etc.
 * Clients using the settings API should only concern themselves with {@link eu.bcz.micetpvp.setting.event.SettingUpdateEvent},
 * {@link eu.bcz.micetpvp.setting.SettingHandler#getSetting(java.util.UUID, Setting)} and
 * {@link eu.bcz.micetpvp.setting.SettingHandler#updateSetting(org.bukkit.entity.Player, Setting, boolean)},
 */
package eu.bcz.micetpvp.setting;