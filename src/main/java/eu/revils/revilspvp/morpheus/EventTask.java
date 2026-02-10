package eu.revils.revilspvp.morpheus;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.lobby.LobbyHandler;
import eu.revils.revilspvp.lobby.LobbyUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;

public class EventTask extends BukkitRunnable {
    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            LobbyHandler handler = RevilsPvP.getInstance().getLobbyHandler();
            ItemStack eventItem = EventItems.getEventItem();

            if (handler.isInLobby(player)) {
                List<Game> games = GameQueue.INSTANCE.getCurrentGames();
                Game game = GameQueue.INSTANCE.getCurrentGame(player);
                ItemStack eventItem = EventItems.getEventItem();

                if (games.isEmpty()) {
                    removeEventItem(player, eventItem);
                    continue;
                }

                if (game != null) continue;

                if (eventItem != null && !player.getInventory().contains(eventItem)
                        && !RevilsPvP.getInstance().getPartyHandler().hasParty(player)) {
                    LobbyUtils.resetInventory(player);
                }

            } else {
                Game game = GameQueue.INSTANCE.getCurrentGame(player);
                if (game != null && game.getPlayers().contains(player)) {
                    removeEventItem(player, eventItem);
                }
            }
        }
    }

    private void removeEventItem(Player player, ItemStack eventItem) {
        if (eventItem == null) {
            return;
        }

        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack != null && stack.isSimilar(eventItem)) {
                player.getInventory().setItem(i, null);
            }
        }
    }
}
