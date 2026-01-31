package eu.revils.revilspvp.command;

import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class EditPotionModifyCommand {

    @Command(names = { "editPotion modify" }, permission = "op")
    public static void editPotionModify(Player sender, @Param(name = "effect") String effect,
            @Param(name = "seconds") int seconds, @Param(name = "amplifier") int amplifier) {
        PotionEffectType effectType = PotionEffectType.getByName(effect.toUpperCase());
        ItemStack hand = sender.getItemInHand();

        if (hand == null || hand.getType() != Material.POTION) {
            sender.sendMessage(
                    eu.revils.revilspvp.RevilsPvP.getInstance().getMessageConfig().get("admin.edit-potion.no-potion"));
            return;
        }

        if (effectType == null) {
            sender.sendMessage(eu.revils.revilspvp.RevilsPvP.getInstance().getMessageConfig()
                    .get("admin.edit-potion.parse-error").replace("<effect>", effect));
            return;
        }

        PotionMeta meta = (PotionMeta) hand.getItemMeta();
        meta.addCustomEffect(new PotionEffect(effectType, seconds * 20, amplifier), true);
        hand.setItemMeta(meta);

        sender.sendMessage(
                eu.revils.revilspvp.RevilsPvP.getInstance().getMessageConfig().get("admin.edit-potion.success")
                        .replace("<effect>", effectType.getName())
                        .replace("<amplifier>", String.valueOf(amplifier))
                        .replace("<seconds>", String.valueOf(seconds)));
        sender.updateInventory();
    }

}