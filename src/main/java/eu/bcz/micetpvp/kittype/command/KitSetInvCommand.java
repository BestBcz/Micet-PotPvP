package eu.bcz.micetpvp.kittype.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.util.ItemUtils;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.ArrayList;

public final class KitSetInvCommand {

    @Command(names = { "kittype setinv" }, permission = "op", description = "Sets a kit-type default inventory, armor and potion effects from your current build state")
    public static void execute(Player player, @Param(name = "kitname") KitType kitType) {
        if (!player.hasMetadata("Build")) {
            player.sendMessage(ChatColor.RED + "You must be in build mode to use this command.");
            return;
        }

        kitType.setDefaultArmor(ItemUtils.cloneItems(player.getInventory().getArmorContents()));
        kitType.setDefaultInventory(ItemUtils.cloneItems(player.getInventory().getContents()));
        kitType.setDefaultPotionEffects(new ArrayList<>(player.getActivePotionEffects()));
        kitType.saveAsync();

        player.sendMessage(ChatColor.GREEN + "Updated kit type " + kitType.getColoredDisplayName() + ChatColor.GREEN + " with your inventory, armor and potion effects.");
        MicetPvP.getInstance().getLogger().info("[KitType] " + player.getName() + " updated default inventory for " + kitType.getId());
    }
}
