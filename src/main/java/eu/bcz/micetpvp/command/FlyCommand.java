package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;
import eu.bcz.micetpvp.lobby.LobbyHandler;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class FlyCommand {
    @Command(names = { "fly", "flymode", "flight" }, permission = "donator.fly")
    public static void onCommandExecute(Player sender) {
        LobbyHandler lobbyHandler = MicetPvP.getInstance().getLobbyHandler();
        if (!lobbyHandler.isInLobby(sender)) {
            return;
        }
        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("general.fly-mode-enabled"));
        sender.setAllowFlight(true);
        sender.setFlying(true);
    }
}
