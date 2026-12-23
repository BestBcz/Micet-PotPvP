package eu.bcz.micetpvp.arena.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.io.File;

public final class ArenaCreateSchematicCommand {

    @Command(names = { "arena createSchematic" }, permission = "op")
    public static void arenaCreateSchematic(Player sender, @Param(name = "schematic") String schematicName) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();

        if (arenaHandler.getSchematic(schematicName) != null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.create.exists")
                    .replace("<name>", schematicName));
            return;
        }

        ArenaSchematic schematic = new ArenaSchematic(schematicName);
        File schemFile = schematic.getSchematicFile();

        if (!schemFile.exists()) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.create.no-file")
                    .replace("<name>", schematicName)
                    .replace("<path>", schemFile.getPath()));
            return;
        }

        arenaHandler.registerSchematic(schematic);

        try {
            schematic.pasteModelArena();
            arenaHandler.saveSchematics();
        } catch (Exception ex) {
            arenaHandler.unregisterSchematic(schematic);
            throw new RuntimeException(ex);
        }

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.create.success"));
    }

}