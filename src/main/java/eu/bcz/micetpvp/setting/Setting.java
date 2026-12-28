package eu.bcz.micetpvp.setting;

import com.google.common.collect.ImmutableList;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

@AllArgsConstructor
public enum Setting {

    SHOW_SCOREBOARD("menu.show-scoreboard-name", ImmutableList.of("menu.show-scoreboard-description"), Material.ITEM_FRAME,
            "menu.show-scoreboard-enabled", "menu.show-scoreboard-disabled", true, null),
    SHOW_SPECTATOR_JOIN_MESSAGES("menu.show-spectator-join-messages-name", ImmutableList.of("menu.show-spectator-join-messages-description"), Material.BONE,
            "menu.show-spectator-join-messages-enabled", "menu.show-spectator-join-messages-disabled", true, null),
    VIEW_OTHER_SPECTATORS("menu.view-other-spectators-name", ImmutableList.of("menu.view-other-spectators-description"), Material.GLASS_BOTTLE,
            "menu.view-other-spectators-enabled", "menu.view-other-spectators-disabled", true, null),
    ALLOW_SPECTATORS("menu.allow-spectators-name", ImmutableList.of("menu.allow-spectators-description"), Material.REDSTONE_TORCH_ON,
            "menu.allow-spectators-enabled", "menu.allow-spectators-disabled", true, null),
    RECEIVE_DUELS("menu.receive-duels-name", ImmutableList.of("menu.receive-duels-description"), Material.FIREBALL,
            "menu.receive-duels-enabled", "menu.receive-duels-disabled", true, null),
    VIEW_OTHERS_LIGHTNING("menu.view-others-lightning-name", ImmutableList.of("menu.view-others-lightning-description"), Material.TORCH,
            "menu.view-others-lightning-enabled", "menu.view-others-lightning-disabled", true, null),
    NIGHT_MODE("menu.night-mode-name", ImmutableList.of("menu.night-mode-description"), Material.GLOWSTONE,
            "menu.night-mode-enabled", "menu.night-mode-disabled", false, null),
    BLOCK_HIT_SOUND("menu.block-hit-sound-name", ImmutableList.of("menu.block-hit-sound-description"), Material.ANVIL,
            "menu.block-hit-sound-enabled", "menu.block-hit-sound-disabled", false, null),
    SEE_TOURNAMENT_JOIN_MESSAGE("menu.see-tournament-join-message-name", ImmutableList.of("menu.see-tournament-join-message-description"), Material.IRON_DOOR,
            "menu.see-tournament-join-message-enabled", "menu.see-tournament-join-message-disabled", false, null),
    SEE_TOURNAMENT_ELIMINATION_MESSAGES("menu.see-tournament-elimination-messages-name", ImmutableList.of("menu.see-tournament-elimination-messages-description"), Material.SKULL_ITEM,
            "menu.see-tournament-elimination-messages-enabled", "menu.see-tournament-elimination-messages-disabled", false, null),
    REQUEUE_IN_HELD_SLOT(
            "settings.requeue.name",
            ImmutableList.of("settings.requeue.description"),
            Material.PAPER,
            "settings.requeue.held",
            "settings.requeue.fixed",
            true,
            null
    ),
    MENU_LANGUAGE_ENGLISH(
            "settings.language.name",
            ImmutableList.of(),
            Material.LEVER,
            "English",
            "简体中文",
            false,
            null
    );

    /**
     * Friendly (colored) display name for this setting
     */
    @Getter
    private final String name;

    /**
     * Friendly (colored) description for this setting
     */
    @Getter
    private final List<String> description;

    /**
     * Material to be used when rendering an icon for this setting
     *
     * @see eu.bcz.micetpvp.setting.menu.SettingButton
     */
    @Getter
    private final Material icon;

    /**
     * Text to be shown when rendering an icon for this setting, while enabled
     *
     * @see eu.bcz.micetpvp.setting.menu.SettingButton
     */
    @Getter
    private final String enabledText;

    /**
     * Text to be shown when rendering an icon for this setting, while enabled
     *
     * @see eu.bcz.micetpvp.setting.menu.SettingButton
     */
    @Getter
    private final String disabledText;

    /**
     * Default value for this setting, will be used for players who haven't
     * updated the setting and if a player's settings fail to load.
     */
    private final boolean defaultValue;

    /**
     * The permission required to be able to see and update this setting,
     * null means no permission is required to update/see.
     */
    private final String permission;

    // Using @Getter means the method would be 'isDefaultValue',
    // which doesn't correctly represent this variable.
    public boolean getDefaultValue() {
        return defaultValue;
    }

    public boolean canUpdate(Player player) {
        return permission == null || player.hasPermission(permission);
    }

}
