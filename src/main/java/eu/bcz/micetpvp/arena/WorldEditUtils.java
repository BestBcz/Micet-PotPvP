package eu.bcz.micetpvp.arena;

import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.EditSessionFactory;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.bukkit.BukkitWorld;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.schematic.SchematicFormat;

import eu.bcz.micetpvp.MicetPvP;
import eu.revils.revilspvp.kt.util.Cuboid;

import org.bukkit.Location;
import org.bukkit.Material;

import java.io.File;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class WorldEditUtils {

    private static com.sk89q.worldedit.world.World worldEditWorld;

    public static void primeWorldEditApi() {
        if (worldEditWorld != null) {
            return;
        }

        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();
        worldEditWorld = new BukkitWorld(arenaHandler.getArenaWorld());
    }

    private static EditSession newEditSession(boolean fastMode) {
        primeWorldEditApi();

        EditSessionFactory esFactory = WorldEdit.getInstance().getEditSessionFactory();
        EditSession session = esFactory.getEditSession(worldEditWorld, Integer.MAX_VALUE);
        if (fastMode) {
            session.setFastMode(true);
        }
        return session;
    }

    public static CuboidClipboard paste(ArenaSchematic schematic, Vector pasteAt) throws Exception {
        CuboidClipboard clipboard = SchematicFormat.MCEDIT.load(schematic.getSchematicFile());
        EditSession session = newEditSession(true);
        pasteClipboard(clipboard, session, pasteAt);
        return clipboard;
    }

    static void pasteClipboard(CuboidClipboard clipboard, EditSession session, Vector pasteAt)
            throws MaxChangedBlocksException {
        // systems like the ArenaGrid assume that pastes will 'begin' directly at the Vector
        // provided. to ensure we can do this, we manually clear any offset (distance from
        // corner of schematic to player) to ensure our pastes aren't dependant on the
        // location of the player when copied
        clipboard.setOffset(new Vector(0, 0, 0));

        // Suppress block physics during block-by-block pastes so multi-block and attached
        // structures (such as beds enclosed by defence blocks) cannot break and drop
        // before adjacent blocks finish pasting.
        session.setFastMode(true);
        try {
            clipboard.paste(session, pasteAt, true);
        } finally {
            session.flushQueue();
        }
    }

    public static void save(ArenaSchematic schematic, Vector saveFrom) throws Exception {
        EditSession session = newEditSession(false);

        Vector schematicSize = readSchematicSize(schematic);

        CuboidClipboard newSchematic = new CuboidClipboard(schematicSize, saveFrom);
        newSchematic.copy(session);

        SchematicFormat.MCEDIT.save(newSchematic, schematic.getSchematicFile());
    }

    public static void clear(Cuboid bounds) {
        clear(
            new Vector(bounds.getLowerX(), bounds.getLowerY(), bounds.getLowerZ()),
            new Vector(bounds.getUpperX(), bounds.getUpperY(), bounds.getUpperZ())
        );
    }

    public static void clear(Vector lower, Vector upper) {
        EditSession session = newEditSession(true);
        clearRegion(worldEditWorld, session, lower, upper);
    }

    static void clearRegion(com.sk89q.worldedit.world.World world, EditSession session, Vector lower, Vector upper) {
        BaseBlock air = new BaseBlock(Material.AIR.getId());
        Region region = new CuboidRegion(world, lower, upper);

        session.setFastMode(true);
        try {
            session.setBlocks(region, air);
        } catch (MaxChangedBlocksException ex) {
            // our block change limit is Integer.MAX_VALUE, so will never
            // have to worry about this happening
            throw new RuntimeException(ex);
        } finally {
            session.flushQueue();
        }
    }

    public static Vector readSchematicSize(ArenaSchematic schematic) throws Exception {
        File schematicFile = schematic.getSchematicFile();
        CuboidClipboard clipboard = SchematicFormat.MCEDIT.load(schematicFile);

        return clipboard.getSize();
    }

    public static Location vectorToLocation(Vector vector) {
        ArenaHandler arenaHandler = MicetPvP.getInstance().getArenaHandler();

        return new Location(
            arenaHandler.getArenaWorld(),
            vector.getBlockX(),
            vector.getBlockY(),
            vector.getBlockZ()
        );
    }

}