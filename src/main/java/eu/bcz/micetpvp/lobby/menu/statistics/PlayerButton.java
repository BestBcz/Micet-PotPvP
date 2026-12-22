package eu.bcz.micetpvp.lobby.menu.statistics;

import eu.bcz.micetpvp.locale.MenuText;

import com.google.common.collect.Lists;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public class PlayerButton extends Button {

    private EloHandler eloHandler = MicetPvP.getInstance().getEloHandler();

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA + getColoredName(player) + ChatColor.BOLD + MenuText.text(player, "ui.s-statistics");
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = Lists.newArrayList();

        description.add(ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "---------------------------");
        description.add(ChatColor.YELLOW + " ▪ " + ChatColor.WHITE + MenuText.text(player, "ui.global") + ChatColor.GRAY + " - " + ChatColor.GREEN + eloHandler.getGlobalElo(player.getUniqueId()) + " ELO");

        for (KitType kitType : KitType.getAllTypes()) {
            if (kitType.isSupportsRanked()) {
                description.add(ChatColor.YELLOW + " ▪ " + ChatColor.WHITE + kitType.getMenuDisplayName() + ChatColor.GRAY + " - " + ChatColor.GREEN + eloHandler.getElo(player, kitType) + " ELO");
            }
        }

        description.add(ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "---------------------------");

        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.SKULL_ITEM;
    }

    @Override
    public byte getDamageValue(Player player) {
        return (byte) 3;
    }

    private String getColoredName(Player player) {
        return player.getName();
    }
}
