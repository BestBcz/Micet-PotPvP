package eu.bcz.micetpvp.arena;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import eu.bcz.micetpvp.MicetPvP;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitRunnable;

import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.Vector;

import lombok.Getter;
import eu.revils.revilspvp.kt.util.Cuboid;

/**
 * Represents the grid on the world
 *
 *   Z ------------->
 *  X  (1,1) (1,2)
 *  |  (2,1) (2,2)
 *  |  (3,1) (3,2)
 *  |  (4,1) (4,2)
 *  V
 *
 *  X is per {@link ArenaSchematic} and is stored in {@link ArenaSchematic#gridIndex}.
 *  Z is per {@link Arena} and is the {@link Arena}'s {@link Arena#copy}.
 *
 *  Each arena is allocated {@link #GRID_SPACING_Z} by {@link #GRID_SPACING_X} blocks
 *
 * @author Mazen Kotb
 */
public final class ArenaGrid {

    /**
     * 'Starting' point of the grid. Expands (+, +) from this point.
     */
    public static final Vector STARTING_POINT = new Vector(1_000, 80, 1_000);

    public static final int GRID_SPACING_X = 300;
    public static final int GRID_SPACING_Z = 300;

    @Getter private boolean busy = false;

    public void scaleCopies(ArenaSchematic schematic, int desiredCopies, Runnable callback) {
        scaleCopies(schematic, desiredCopies, callback, throwable -> {
            if (throwable instanceof RuntimeException) {
                throw (RuntimeException) throwable;
            }

            throw new RuntimeException(throwable);
        });
    }

    public void scaleCopies(ArenaSchematic schematic, int desiredCopies, Runnable callback,
            Consumer<Throwable> failureCallback) {
        if (desiredCopies < 0) {
            throw new IllegalArgumentException("Arena copy count cannot be negative.");
        }

        if (busy) {
            throw new IllegalStateException("Grid is busy!");
        }

        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        int currentCopies = arenaHandler.countArenas(schematic);

        if (currentCopies == desiredCopies) {
            callback.run();
            return;
        }

        busy = true;

        if (currentCopies > desiredCopies) {
            int toDelete = currentCopies - desiredCopies;
            List<Arena> deletionCandidates = new ArrayList<>();

            for (Arena arena : arenaHandler.getArenas(schematic)) {
                if (!arena.isInUse()) {
                    deletionCandidates.add(arena);
                }
            }

            deletionCandidates.sort(Comparator.comparingInt(Arena::getCopy).reversed());

            if (deletionCandidates.size() < toDelete) {
                busy = false;
                throw new IllegalStateException("Not enough unused arena copies can be removed.");
            }

            deleteArenas(deletionCandidates.subList(0, toDelete), callback, failureCallback);
        } else {
            createArenas(schematic, desiredCopies - currentCopies, callback, failureCallback);
        }
    }

    private void createArenas(ArenaSchematic schematic, int toCreate, Runnable callback,
            Consumer<Throwable> failureCallback) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();

        new BukkitRunnable() {

            int created = 0;
            int nextCopy = 1;
            CuboidClipboard cachedClipboard = null;

            @Override
            public void run() {
                while (arenaHandler.getArena(schematic, nextCopy) != null) {
                    nextCopy++;
                }

                int copy = nextCopy++; // arenas are 1-indexed, not 0
                int xStart = STARTING_POINT.getBlockX() + (GRID_SPACING_X * schematic.getGridIndex());
                int zStart = STARTING_POINT.getBlockZ() + (GRID_SPACING_Z * copy);

                try {
                    if (cachedClipboard == null) {
                        cachedClipboard = WorldEditUtils.loadSchematic(schematic);
                    }
                    Arena createdArena = createArena(schematic, cachedClipboard, xStart, zStart, copy);
                    arenaHandler.registerArena(createdArena);
                } catch (Throwable throwable) {
                    finishFailure(throwable, failureCallback);
                    cancel();
                    return;
                }

                created++;

                if (created == toCreate) {
                    finishSuccess(callback, failureCallback);
                    cancel();
                }
            }

        }.runTaskTimer(MicetPvP.getInstance(), 8L, 8L);
    }

    private void deleteArenas(List<Arena> arenas, Runnable callback, Consumer<Throwable> failureCallback) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();

        new BukkitRunnable() {

            int deleted = 0;

            @Override
            public void run() {
                Arena existing = arenas.get(deleted);

                try {
                    WorldEditUtils.clear(existing.getBounds());
                    arenaHandler.unregisterArena(existing);
                } catch (Throwable throwable) {
                    finishFailure(throwable, failureCallback);
                    cancel();
                    return;
                }

                deleted++;

                if (deleted == arenas.size()) {
                    finishSuccess(callback, failureCallback);
                    cancel();
                }
            }

        }.runTaskTimer(MicetPvP.getInstance(), 8L, 8L);
    }

    private void finishSuccess(Runnable callback, Consumer<Throwable> failureCallback) {
        try {
            MicetPvP.getInstance().getArenaHandler().saveArenas();
        } catch (Throwable throwable) {
            busy = false;
            failureCallback.accept(throwable);
            return;
        }

        busy = false;
        callback.run();
    }

    private void finishFailure(Throwable throwable, Consumer<Throwable> failureCallback) {
        try {
            MicetPvP.getInstance().getArenaHandler().saveArenas();
        } catch (IOException saveException) {
            throwable.addSuppressed(saveException);
        }

        busy = false;
        failureCallback.accept(throwable);
    }

    private Arena createArena(ArenaSchematic schematic, CuboidClipboard clipboard, int xStart, int zStart, int copy) {
        Vector pasteAt = new Vector(xStart, STARTING_POINT.getY(), zStart);

        try {
            WorldEditUtils.clear(
                new Vector(xStart, 0, zStart),
                new Vector(
                    xStart + GRID_SPACING_X - 1,
                    255,
                    zStart + GRID_SPACING_Z - 1
                )
            );
            WorldEditUtils.paste(clipboard, pasteAt);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }

        Location lowerCorner = WorldEditUtils.vectorToLocation(pasteAt);
        Location upperCorner = WorldEditUtils.vectorToLocation(pasteAt.add(clipboard.getSize()));

        return new Arena(
            schematic.getName(),
            copy,
            new Cuboid(lowerCorner, upperCorner)
        );
    }

    public void free() {
        busy = false;
    }

}
