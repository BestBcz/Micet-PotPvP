package eu.bcz.micetpvp.arena.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.util.LocationUtils;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ArenaListArenasCommand {

    @Command(names = { "arena listArenas" }, permission = "op")
    public static void arenaListArenas(Player sender, @Param(name = "schematic") String schematicName) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        ArenaSchematic schematic = arenaHandler.getSchematic(schematicName);

        if (schematic == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.schematic.not-found")
                    .replace("<name>", schematicName));
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.schematic.list-hint"));
            return;
        }

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.list.header").replace("<name>",
                schematic.getName()));

        for (Arena arena : arenaHandler.getArenas(schematic)) {
            String locationStr = LocationUtils.locToStr(arena.getSpectatorSpawn());
            String occupiedStr = arena.isInUse()
                    ? MicetPvP.getInstance().getMessageConfig().get("admin.arena.list.in-use")
                    : MicetPvP.getInstance().getMessageConfig().get("admin.arena.list.open");

            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.list.format")
                    .replace("<copy>", String.valueOf(arena.getCopy()))
                    .replace("<location>", locationStr)
                    .replace("<status>", occupiedStr));
        }
    }

}