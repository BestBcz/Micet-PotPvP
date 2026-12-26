package eu.revils.revilspvp.kt.util;

import org.bukkit.Sound;
import org.bukkit.entity.Player;

public enum SoundCompat {
    NEUTRAL_CLICK("CLICK", 20F, 1F, "UI_BUTTON_CLICK", 1F, 1F),
    SUCCESSFUL_CLICK("NOTE_PIANO", 20F, 15F, "BLOCK_NOTE_HARP", 20F, 15F),
    FAILED_CLICK("DIG_GRASS", 20F, 0.1F, "BLOCK_GRASS_BREAK", 20F, 0.1F),
    MESSAGE_RECEIVED("SUCCESSFUL_HIT", 1F, 0.1F, "ENTITY_ARROW_HIT_PLAYER", 1F, 0.1F);

    private final Sound sound;
    private final float volume;
    private final float pitch;

    SoundCompat(String legacy, float oldVolume, float oldPitch, String current, float volume, float pitch) {
        Sound resolved;
        try {
            resolved = Sound.valueOf(legacy);
            volume = oldVolume;
            pitch = oldPitch;
        } catch (IllegalArgumentException e) {
            resolved = Sound.valueOf(current);
        }
        this.sound = resolved;
        this.volume = volume;
        this.pitch = pitch;
    }

    public void playSound(Player player) {
        player.playSound(player.getLocation(), sound, volume, pitch);
    }
}
