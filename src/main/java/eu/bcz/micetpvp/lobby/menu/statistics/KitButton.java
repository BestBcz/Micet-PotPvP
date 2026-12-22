package eu.bcz.micetpvp.lobby.menu.statistics;

import eu.bcz.micetpvp.locale.MenuText;

import java.util.List;
import java.util.Map.Entry;

import eu.bcz.micetpvp.MicetPvP;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import com.google.common.collect.Lists;

import eu.bcz.micetpvp.elo.EloHandler;
import eu.bcz.micetpvp.kittype.KitType;


public class KitButton extends Button {

    private EloHandler eloHandler = MicetPvP.getInstance().getEloHandler();

    private KitType kitType;

    public KitButton(KitType kitType) {
        this.kitType = kitType;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA.toString() + ChatColor.BOLD + kitType.getMenuDisplayName() + ChatColor.GRAY + " \u2758 " + ChatColor.WHITE + MenuText.text(player, "ui.top-10");
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = Lists.newArrayList();

        description.add(ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "---------------------------");

        int counter = 1;

        for (Entry<String, Integer> entry : eloHandler.topElo(kitType).entrySet()) {
            String color = (counter <= 3 ? ChatColor.YELLOW : ChatColor.YELLOW).toString();
            description.add(color + " #" + counter + " " + ChatColor.WHITE + entry.getKey() + ChatColor.GRAY + " - " + ChatColor.GREEN + entry.getValue() + " ELO");

            counter++;
        }

        description.add(ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "---------------------------");

        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return kitType.getIcon().getItemType();
    }

    @Override
    public byte getDamageValue(Player player) {
        return kitType.getIcon().getData();
    }
}
