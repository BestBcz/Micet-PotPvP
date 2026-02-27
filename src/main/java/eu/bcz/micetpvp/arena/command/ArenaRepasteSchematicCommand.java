package eu.bcz.micetpvp.arena.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaGrid;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ArenaRepasteSchematicCommand {

    @Command(names = { "arena repasteSchematic" }, permission = "op")
    public static void arenaRepasteSchematic(Player sender, @Param(name = "schematic") String schematicName) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        ArenaSchematic schematic = arenaHandler.getSchematic(schematicName);

        if (schematic == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.schematic.not-found")
                    .replace("<name>", schematicName));
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.schematic.list-hint"));
            return;
        }

        int currentCopies = arenaHandler.countArenas(schematic);

        if (currentCopies == 0) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.repaste.no-copies")
                    .replace("<name>", schematic.getName()));
            return;
        }

        ArenaGrid arenaGrid = arenaHandler.getGrid();

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.repaste.starting"));

        arenaGrid.scaleCopies(schematic, 0, () -> {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.repaste.removed-old"));

            arenaGrid.scaleCopies(schematic, currentCopies, () -> {
                sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.repaste.success")
                        .replace("<count>", String.valueOf(currentCopies))
                        .replace("<name>", schematic.getName()));
            });
        });
    }

}