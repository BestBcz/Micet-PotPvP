package eu.revils.revilspvp.arena.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.arena.Arena;
import eu.revils.revilspvp.arena.ArenaHandler;
import eu.revils.revilspvp.arena.ArenaSchematic;
import eu.revils.revilspvp.util.LocationUtils;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ArenaListArenasCommand {

    @Command(names = { "arena listArenas" }, permission = "op")
    public static void arenaListArenas(Player sender, @Param(name = "schematic") String schematicName) {
        ArenaHandler arenaHandler = RevilsPvP.getInstance().getArenaHandler();
        ArenaSchematic schematic = arenaHandler.getSchematic(schematicName);

        if (schematic == null) {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.schematic.not-found")
                    .replace("<name>", schematicName));
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.schematic.list-hint"));
            return;
        }

        sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.list.header").replace("<name>",
                schematic.getName()));

        for (Arena arena : arenaHandler.getArenas(schematic)) {
            String locationStr = LocationUtils.locToStr(arena.getSpectatorSpawn());
            String occupiedStr = arena.isInUse()
                    ? RevilsPvP.getInstance().getMessageConfig().get("admin.arena.list.in-use")
                    : RevilsPvP.getInstance().getMessageConfig().get("admin.arena.list.open");

            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.list.format")
                    .replace("<copy>", String.valueOf(arena.getCopy()))
                    .replace("<location>", locationStr)
                    .replace("<status>", occupiedStr));
        }
    }

}