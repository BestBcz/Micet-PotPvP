package eu.bcz.micetpvp.postmatchinv.menu;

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
    public String getName(Player player) { return ChatColor.GREEN + "Statistics"; }

    @Override
    public List<String> getDescription(Player player) {
        List<String> lines = new ArrayList<>();
        lines.add(line("Hits", snapshot.getTotalHits()));
        lines.add(line("Blocked Hits", snapshot.getBlockedHits()));
        lines.add(line("Critical Hits / 暴击次数", snapshot.getCriticalHits()));
        lines.add(line("Longest Combo", snapshot.getLongestCombo()));
        if (snapshot.getHealingMethodUsed() == HealingMethod.POTIONS) {
            lines.add(line("Potion Accuracy", accuracy(snapshot.getThrownHp(), snapshot.getMissedHp())));
            if ("DEBUFF".equals(snapshot.getKitId()) || "VANILLA".equals(snapshot.getKitId())) {
                lines.add(line("Debuff Accuracy", accuracy(snapshot.getThrownDebuffs(), snapshot.getMissedDebuffs())));
            }
        }
        return lines;
    }

    private String line(String label, Object value) {
        return ChatColor.LIGHT_PURPLE + label + ": " + ChatColor.YELLOW + value;
    }

    private String accuracy(double thrown, double missed) {
        return thrown == 0 ? "N/A" : (100 - (int) (missed / thrown * 100)) + "%";
    }

    @Override
    public Material getMaterial(Player player) { return Material.DIAMOND_SWORD; }
}