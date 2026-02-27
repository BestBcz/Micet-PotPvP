package eu.bcz.micetpvp.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.util.VisibilityUtils;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;

public final class SilentCommand {

    @Command(names = { "silent" }, permission = "revilspvp.silent")
    public static void silent(Player sender) {
        if (sender.hasMetadata("ModMode")) {
            sender.removeMetadata("ModMode", MicetPvP.getInstance());
            sender.removeMetadata("invisible", MicetPvP.getInstance());

            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.silent-mode-disabled"));
        } else {
            sender.setMetadata("ModMode", new FixedMetadataValue(MicetPvP.getInstance(), true));
            sender.setMetadata("invisible", new FixedMetadataValue(MicetPvP.getInstance(), true));

            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.silent-mode-enabled"));
        }

        VisibilityUtils.updateVisibility(sender);
    }

}