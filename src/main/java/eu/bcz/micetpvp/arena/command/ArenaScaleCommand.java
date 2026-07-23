package eu.bcz.micetpvp.arena.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.entity.Player;

import java.util.logging.Level;

public final class ArenaScaleCommand {

    @Command(names = { "arena scale" }, permission = "op")
    public static void arenaScale(Player sender, @Param(name = "schematic") String schematicName,
            @Param(name = "count") int count) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        ArenaSchematic schematic = arenaHandler.getSchematic(schematicName);

        if (schematic == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.schematic.not-found")
                    .replace("<name>", schematicName));
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.schematic.list-hint"));
            return;
        }

        if (count < 0) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.scale.invalid-count"));
            return;
        }

        if (arenaHandler.getGrid().isBusy()) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.scale.grid-busy"));
            return;
        }

        int copiesToRemove = Math.max(arenaHandler.countArenas(schematic) - count, 0);
        long unusedCopies = arenaHandler.getArenas(schematic).stream().filter(arena -> !arena.isInUse()).count();

        if (unusedCopies < copiesToRemove) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.scale.in-use"));
            return;
        }

        sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.scale.starting"));

        arenaHandler.getGrid().scaleCopies(schematic, count, () -> {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.scale.success")
                    .replace("<name>", schematic.getName())
                    .replace("<count>", String.valueOf(count)));
        }, throwable -> {
            MicetPvP.getInstance().getLogger().log(Level.SEVERE,
                    "Failed to scale arena schematic " + schematic.getName(), throwable);
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("admin.arena.scale.failed")
                    .replace("<name>", schematic.getName()));
        });
    }

    @Command(names = "arena rescaleall", permission = "op")
    public static void arenaRescaleAll(Player sender) {
        MicetPvP.getInstance().getArenaHandler().getSchematics().forEach(schematic -> {
            ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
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
