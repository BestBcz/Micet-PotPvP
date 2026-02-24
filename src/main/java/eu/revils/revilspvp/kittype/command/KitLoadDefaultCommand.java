package eu.revils.revilspvp.kittype.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.kittype.KitType;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

public final class KitLoadDefaultCommand {

    @Command(names = "kit loadDefault", permission = "op")
    public static void kitLoadDefault(Player sender, @Param(name = "kit type") KitType kitType) {
        sender.getInventory().setArmorContents(kitType.getDefaultArmor());
        sender.getInventory().setContents(kitType.getDefaultInventory());

        for (PotionEffect potionEffect : sender.getActivePotionEffects()) {
            sender.removePotionEffect(potionEffect.getType());
        }
        for (PotionEffect potionEffect : kitType.getDefaultPotionEffects()) {
            sender.addPotionEffect(potionEffect, true);
        }

        sender.updateInventory();

        sender.sendMessage(eu.revils.revilspvp.RevilsPvP.getInstance().getMessageConfig()
                .get("admin.kittype.load.success").replace("<kit>", kitType.toString()));
    }

}