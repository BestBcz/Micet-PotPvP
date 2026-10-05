package eu.bcz.micetpvp.rematch.listener;

import eu.bcz.micetpvp.util.InventoryUtils;
import eu.bcz.micetpvp.util.ItemListener;
import eu.bcz.micetpvp.duel.command.AcceptCommand;
import eu.bcz.micetpvp.duel.command.DuelCommand;
import eu.bcz.micetpvp.rematch.RematchData;
import eu.bcz.micetpvp.rematch.RematchHandler;
import eu.bcz.micetpvp.rematch.RematchItems;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class RematchItemListener extends ItemListener {

    public RematchItemListener(RematchHandler rematchHandler) {
        addHandler(RematchItems.REQUEST_REMATCH_ITEM, player -> {
            RematchData rematchData = rematchHandler.getRematchData(player);

            if (rematchData != null) {
                Player target = Bukkit.getPlayer(rematchData.getTarget());

                // Check if target is online
                if (target == null || !target.isOnline()) {
                    player.sendMessage(ChatColor.RED + "Target player is no longer online.");
                    return;
                }

                // Try to send the duel request - only update items if successful
                boolean success = DuelCommand.duel(player, target, rematchData.getKitType(), rematchData.getMapRange(), rematchData.getKbSelection(), rematchData.getBuildUhcMode());

                if (!success) {
                    // Duel request failed validation, don't update items
                    return;
                }

                // 设置 RematchData 状态标记，确保物品栏刷新时状态不会丢失
                rematchData.setSentRequest(true);
                RematchData targetRematchData = rematchHandler.getRematchData(target);
                if (targetRematchData != null) {
                    targetRematchData.setReceivedRequest(true);
                }

                // Update Sender (Player A) -> SENT_REMATCH
                // Assuming they are holding it:
                if (player.getItemInHand().isSimilar(RematchItems.REQUEST_REMATCH_ITEM)) {
                    player.setItemInHand(RematchItems.SENT_REMATCH_ITEM.clone());
                } else {
                    // Check specific slots just in case
                    for (int i = 0; i < 9; i++) {
                        ItemStack s = player.getInventory().getItem(i);
                        if (s != null && s.isSimilar(RematchItems.REQUEST_REMATCH_ITEM)) {
                            player.getInventory().setItem(i, RematchItems.SENT_REMATCH_ITEM.clone());
                            break;
                        }
                    }
                }
                player.updateInventory();

                // Update Target (Player B) -> ACCEPT_REMATCH
                // Target should also have REQUEST_REMATCH_ITEM
                boolean converted = false;
                for (int i = 0; i < 9; i++) {
                    ItemStack s = target.getInventory().getItem(i);
                    if (s != null && s.isSimilar(RematchItems.REQUEST_REMATCH_ITEM)) {
                        target.getInventory().setItem(i, RematchItems.ACCEPT_REMATCH_ITEM.clone());
                        converted = true;
                        break;
                    }
                }
                if (converted) {
                    target.updateInventory();
                    target.sendMessage(ChatColor.AQUA + player.getName()
                            + " requested a rematch! Right-click the item to accept.");
                }
            }
        });

        addHandler(RematchItems.SENT_REMATCH_ITEM,
                p -> p.sendMessage(ChatColor.RED + "You have already sent a rematch request."));

        addHandler(RematchItems.ACCEPT_REMATCH_ITEM, player -> {
            RematchData rematchData = rematchHandler.getRematchData(player);

            if (rematchData != null) {
                Player target = Bukkit.getPlayer(rematchData.getTarget());
                AcceptCommand.accept(player, target);
            }
        });
    }

}
