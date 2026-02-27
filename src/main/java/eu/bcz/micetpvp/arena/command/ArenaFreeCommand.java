package eu.bcz.micetpvp.arena.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ArenaFreeCommand {

    @Command(names = { "arena free" }, permission = "op")
    public static void arenaFree(Player sender) {
        MicetPvP.getInstance().getArenaHandler().getGrid().free();
        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.free.success"));
    }

}