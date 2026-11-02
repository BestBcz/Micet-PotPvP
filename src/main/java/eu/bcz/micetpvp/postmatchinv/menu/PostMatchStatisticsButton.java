package eu.bcz.micetpvp.postmatchinv.menu;

import eu.bcz.micetpvp.locale.MenuText;

import eu.bcz.micetpvp.kittype.HealingMethod;
import eu.bcz.micetpvp.postmatchinv.PostMatchPlayer;
import eu.revils.revilspvp.kt.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import java.util.ArrayList;
import java.util.List;

final class PostMatchStatisticsButton extends Button {
    private final PostMatchPlayer snapshot;

    PostMatchStatisticsButton(PostMatchPlayer snapshot) { this.snapshot = snapshot; }

    @Override
    public String getName(Player player) { return ChatColor.GREEN + MenuText.text(player, "ui.statistics"); }

    @Override
    public List<String> getDescription(Player player) {
        List<String> lines = new ArrayList<>();
        lines.add(line(MenuText.text(player, "ui.hits"), snapshot.getTotalHits()));
        lines.add(line(MenuText.text(player, "ui.blocked-hits"), snapshot.getBlockedHits()));
        lines.add(line(MenuText.text(player, "ui.critical-hits"), snapshot.getCriticalHits()));
        lines.add(line(MenuText.text(player, "ui.longest-combo"), snapshot.getLongestCombo()));
        if (snapshot.getHealingMethodUsed() == HealingMethod.POTIONS) {
            lines.add(line(MenuText.text(player, "ui.potion-accuracy"), accuracy(player, snapshot.getThrownHp(), snapshot.getMissedHp())));
            if ("DEBUFF".equals(snapshot.getKitId()) || "VANILLA".equals(snapshot.getKitId())) {
                lines.add(line(MenuText.text(player, "ui.debuff-accuracy"), accuracy(player, snapshot.getThrownDebuffs(), snapshot.getMissedDebuffs())));
            }
        }
        return lines;
    }

    private String line(String label, Object value) {
        return ChatColor.LIGHT_PURPLE + label + ": " + ChatColor.YELLOW + value;
    }

    private String accuracy(Player player, double thrown, double missed) {
        return thrown == 0 ? MenuText.text(player, "menu.not-available") : (100 - (int) (missed / thrown * 100)) + "%";
    }

    @Override
    public Material getMaterial(Player player) { return Material.DIAMOND_SWORD; }
}