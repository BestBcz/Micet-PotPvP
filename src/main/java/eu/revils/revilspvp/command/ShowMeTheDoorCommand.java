package eu.revils.revilspvp.command;

import com.google.common.collect.ImmutableList;
import eu.revils.revilspvp.kt.command.Command;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ShowMeTheDoorCommand {

    @Command(names = { "showmethedoor" }, permission = "")
    public static void showmethedoor(Player sender) {
        List<String> reasons = eu.revils.revilspvp.RevilsPvP.getInstance().getMessageConfig()
                .getList("showmethedoor.reasons");
        if (reasons == null || reasons.isEmpty())
            return;
        String reason = reasons.get(ThreadLocalRandom.current().nextInt(reasons.size()));
        sender.kickPlayer(ChatColor.YELLOW + reason);
    }

}
