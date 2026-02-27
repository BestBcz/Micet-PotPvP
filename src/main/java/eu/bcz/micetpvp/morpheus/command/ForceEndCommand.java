package eu.bcz.micetpvp.morpheus.command;

import com.qrakn.morpheus.game.Game;
import com.qrakn.morpheus.game.GameQueue;
import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public class ForceEndCommand {

    @Command(names = { "forceend", "event cancel", "stopevent", "cancelevent" }, permission = "op")
    public static void host(Player sender) {
        Game game = GameQueue.INSTANCE.getCurrentGame(sender);

        if (game == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("event.not-in-game"));
            return;
        }
        game.end();
        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("event.force-end"));
    }

}
