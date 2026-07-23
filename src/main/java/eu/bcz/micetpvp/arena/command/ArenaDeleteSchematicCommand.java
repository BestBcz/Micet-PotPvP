package eu.bcz.micetpvp.arena.command;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.arena.ArenaHandler;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;
import org.bukkit.entity.Player;

import java.util.logging.Level;

public final class ArenaDeleteSchematicCommand {

    private static final String CONFIRMATION = "confirm";

    @Command(names = { "arena delete", "arena deleteSchematic" }, permission = "op",
            description = "Deletes an arena schematic and all of its generated copies")
    public static void arenaDelete(Player sender, @Param(name = "schematic") String schematicName,
            @Param(name = "confirmation", defaultValue = "not-confirmed") String confirmation) {
        MicetPvP plugin = MicetPvP.getInstance();
        ArenaHandler arenaHandler = plugin.getArenaHandler();
        ArenaSchematic schematic = arenaHandler.getSchematic(schematicName);

        if (schematic == null) {
            sender.sendMessage(plugin.getMessageConfig().get("admin.arena.schematic.not-found")
                    .replace("<name>", schematicName));
            sender.sendMessage(plugin.getMessageConfig().get("admin.arena.schematic.list-hint"));
            return;
        }

        int copyCount = arenaHandler.countArenas(schematic);

        if (!CONFIRMATION.equalsIgnoreCase(confirmation)) {
            sender.sendMessage(plugin.getMessageConfig().get("admin.arena.delete.confirm")
                    .replace("<name>", schematic.getName())
                    .replace("<count>", String.valueOf(copyCount)));
            return;
        }

        if (arenaHandler.getGrid().isBusy()) {
            sender.sendMessage(plugin.getMessageConfig().get("admin.arena.delete.grid-busy"));
            return;
        }

        int inUseCopies = 0;

        for (Arena arena : arenaHandler.getArenas(schematic)) {
            if (arena.isInUse()) {
                inUseCopies++;
            }
        }

        if (inUseCopies > 0) {
            sender.sendMessage(plugin.getMessageConfig().get("admin.arena.delete.in-use")
                    .replace("<name>", schematic.getName())
                    .replace("<count>", String.valueOf(inUseCopies)));
            return;
        }

        boolean wasEnabled = schematic.isEnabled();
        schematic.setEnabled(false);

        try {
            // Persist the disabled state before the multi-tick block cleanup. If
            // the server stops halfway through, this schematic cannot be chosen
            // for a new match after restart and the command can safely be rerun.
            arenaHandler.saveSchematics();
        } catch (Throwable ex) {
            schematic.setEnabled(wasEnabled);
            reportFailure(sender, schematic, ex);
            return;
        }

        sender.sendMessage(plugin.getMessageConfig().get("admin.arena.delete.starting")
                .replace("<name>", schematic.getName())
                .replace("<count>", String.valueOf(copyCount)));

        try {
            arenaHandler.getGrid().scaleCopies(schematic, 0, () -> {
                boolean modelRemoved = false;

                try {
                    schematic.removeModelArena();
                    modelRemoved = true;
                    arenaHandler.deleteSchematic(schematic);

                    sender.sendMessage(plugin.getMessageConfig().get("admin.arena.delete.success")
                            .replace("<name>", schematic.getName())
                            .replace("<count>", String.valueOf(copyCount)));
                } catch (Throwable throwable) {
                    if (modelRemoved) {
                        try {
                            schematic.pasteModelArena();
                        } catch (Throwable restoreException) {
                            throwable.addSuppressed(restoreException);
                        }
                    }

                    keepDisabled(schematic, throwable);
                    reportFailure(sender, schematic, throwable);
                }
            }, throwable -> {
                keepDisabled(schematic, throwable);
                reportFailure(sender, schematic, throwable);
            });
        } catch (Throwable throwable) {
            restoreEnabledState(schematic, wasEnabled, throwable);
            reportFailure(sender, schematic, throwable);
        }
    }

    private static void restoreEnabledState(ArenaSchematic schematic, boolean enabled, Throwable originalFailure) {
        schematic.setEnabled(enabled);

        try {
            MicetPvP.getInstance().getArenaHandler().saveSchematics();
        } catch (Throwable saveException) {
            originalFailure.addSuppressed(saveException);
        }
    }

    private static void keepDisabled(ArenaSchematic schematic, Throwable originalFailure) {
        schematic.setEnabled(false);

        try {
            MicetPvP.getInstance().getArenaHandler().saveSchematics();
        } catch (Throwable saveException) {
            originalFailure.addSuppressed(saveException);
        }
    }

    private static void reportFailure(Player sender, ArenaSchematic schematic, Throwable throwable) {
        MicetPvP plugin = MicetPvP.getInstance();
        plugin.getLogger().log(Level.SEVERE, "Failed to delete arena schematic " + schematic.getName(), throwable);
        sender.sendMessage(plugin.getMessageConfig().get("admin.arena.delete.failed")
                .replace("<name>", schematic.getName()));
    }

}
