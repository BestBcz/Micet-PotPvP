package eu.bcz.micetpvp.postmatchinv.menu;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.collect.ImmutableList;

import eu.revils.revilspvp.kt.menu.Button;

import eu.revils.revilspvp.kt.util.TimeUtils;
import org.apache.commons.lang.StringUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.stream.Collectors;

final class PostMatchPotionEffectsButton extends Button {

    private final List<PotionEffect> effects;

    PostMatchPotionEffectsButton(List<PotionEffect> effects) {
        this.effects = ImmutableList.copyOf(effects);
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GREEN + MenuText.text(player, "ui.potion-effects");
    }

    @Override
    public List<String> getDescription(Player player) {
        if (!effects.isEmpty()) {
            return effects.stream()
                .map(effect ->
                    ChatColor.AQUA +
                    formatEffectType(player, effect.getType()) +
                    " " +
                    (effect.getAmplifier() + 1) + // 0-indexed to 1-indexed
                    ChatColor.GRAY +
                    " - " +
                    TimeUtils.formatIntoMMSS(effect.getDuration() / 20) // / 20 to convert ticks to seconds
                )
                .collect(Collectors.toList());
        } else {
            return ImmutableList.of(
            "",
            ChatColor.GRAY + MenuText.text(player, "ui.no-potion-effects")
            );
        }
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.POTION;
    }

    private String formatEffectType(Player player, PotionEffectType type) {
        return MenuText.text(player, "menu.effect-" + type.getName().toLowerCase(java.util.Locale.ROOT));
    }

}