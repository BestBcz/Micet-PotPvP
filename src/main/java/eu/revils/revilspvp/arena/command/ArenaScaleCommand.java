package eu.revils.revilspvp.arena.command;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.arena.Arena;
import eu.revils.revilspvp.arena.ArenaHandler;
import eu.revils.revilspvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ArenaScaleCommand {

    @Command(names = { "arena scale" }, permission = "op")
    public static void arenaScale(Player sender, @Param(name = "schematic") String schematicName,
            @Param(name = "count") int count) {
        ArenaHandler arenaHandler = RevilsPvP.getInstance().getArenaHandler();
        ArenaSchematic schematic = arenaHandler.getSchematic(schematicName);

        if (schematic == null) {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.schematic.not-found")
                    .replace("<name>", schematicName));
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.schematic.list-hint"));
            return;
        }

        sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.scale.starting"));

        arenaHandler.getGrid().scaleCopies(schematic, count, () -> {
            sender.sendMessage(RevilsPvP.getInstance().getMessageConfig().get("admin.arena.scale.success")
                    .replace("<name>", schematic.getName())
                    .replace("<count>", String.valueOf(count)));
        });
    }

    @Command(names = "arena rescaleall", permission = "op")
    public static void arenaRescaleAll(Player sender) {
        RevilsPvP.getInstance().getArenaHandler().getSchematics().forEach(schematic -> {
            ArenaHandler arenaHandler = RevilsPvP.getInstance().getArenaHandler();
            int totalCopies = 0;
            int inUseCopies = 0;

            for (Arena arena : arenaHandler.getArenas(schematic)) {
                totalCopies++;
            }

            arenaScale(sender, schematic.getName(), 0);
            arenaScale(sender, schematic.getName(), totalCopies);
        });
    }

}