package eu.bcz.micetpvp.arena;

import com.google.common.base.Preconditions;

import eu.bcz.micetpvp.event.EventType;
import com.sk89q.worldedit.CuboidClipboard;
import com.sk89q.worldedit.Vector;

import java.io.File;

import lombok.Getter;
import lombok.Setter;

/**
 * Represents an arena schematic. See {@link eu.bcz.micetpvp.arena}
 * for a comparision of {@link Arena}s and {@link ArenaSchematic}s.
 */
public final class ArenaSchematic {

    /**
     * Name of this schematic (ex "Candyland")
     */
    @Getter private String name;

    /**
     * If matches can be scheduled on an instance of this arena.
     * Only impacts match scheduling, admin commands are (ignoring visual differences) nonchanged
     */
    @Setter private boolean enabled = false;

    /**
     * Maximum number of players that can occupy an instance of this arena.
     * Some small schematics should only be used for smaller fights
     */
    @Getter @Setter private int maxPlayerCount = 256;

    /**
     * Minimum number of players that can occupy an instance of this arena.
     * Some large schematics should only be used for larger fights
     */
    @Getter @Setter private int minPlayerCount = 2;

    /**
     * If this schematic can be used for ranked matches
     * Some "joke" schematics cannot be used for ranked (due to their nature)
     */
    @Getter @Setter private boolean supportsRanked = false;

    /**
     * If this schematic can be only be used for CaveUHC matches.
     */
    @Getter @Setter private boolean caveUHCOnly = false;

    /**
     * If this schematic can be only be used for archer matches
     * Some schematics are built for specifically archer fights
     */
    @Getter @Setter private boolean teamFightsOnly = false;


    /**
     * If this schematic can be only be used for Sumo matches
     * Some schematics are built for specifically Sumo fights
     */
    @Getter @Setter private boolean sumoOnly = false;

    /**
     * If this schematic can only be used for Boxing matches.
     * Some schematics are built specifically for Boxing fights.
     */
    @Getter @Setter private boolean boxingOnly = false;

    /**
     * If this schematic can be only be used for Spleef matches
     * Some schematics are built for specifically Spleef fights
     */
    @Getter @Setter private boolean spleefOnly = false;

    /**
     * If this schematic can be only be used for BuildUHC matches
     * Some schematics are built for specifically BuildUHC fights
     */
    @Getter @Setter private boolean buildUHCOnly = false;

    /**
     * If this schematic can only be used for BedFight matches.
     */
    @Getter @Setter private boolean bedFightOnly = false;

    /**
     * If this schematic can only be used for TopFight matches.
     */
    @Getter @Setter private boolean topFightOnly = false;

    /**
     * If this schematic can only be used for FireballFight matches.
     */
    @Getter @Setter private boolean fireballFightOnly = false;

    /**
     * If this schematic can only be used for BlockFight (Placement) matches.
     */
    @Getter @Setter private boolean blockFightOnly = false;

    /**
     * If this schematic can only be used for EmeraldRush matches.
     */
    @Getter @Setter private boolean emeraldRushOnly = false;

    /**
     * If this schematic can only be used for SkyWars matches.
     */
    @Getter @Setter private boolean skyWarsOnly = false;

    /**
     * If this schematic can only be used for Final UHC matches.
     */
    @Getter @Setter private boolean finalUhcOnly = false;

    @Getter @Setter private boolean HCFOnly = false;

    @Getter @Setter private String eventName = null;

    /**
     * Index on the X axis on the grid (and in calculations regarding model arenas)
     * @see ArenaGrid
     */
    @Getter @Setter private int gridIndex;

    public ArenaSchematic() {} // for gson

    public ArenaSchematic(String name) {
        this.name = Preconditions.checkNotNull(name, "name");
    }

    public File getSchematicFile() {
        return new File(ArenaHandler.WORLD_EDIT_SCHEMATICS_FOLDER, name + ".schematic");
    }

    public Vector getModelArenaLocation() {
        int xModifier = ArenaGrid.GRID_SPACING_X * gridIndex;

        return new Vector(
            ArenaGrid.STARTING_POINT.getBlockX() - xModifier,
            ArenaGrid.STARTING_POINT.getBlockY(),
            ArenaGrid.STARTING_POINT.getBlockZ()
        );
    }

    public void pasteModelArena() throws Exception {
        Vector start = getModelArenaLocation();
        CuboidClipboard clipboard = WorldEditUtils.loadSchematic(this);
        WorldEditUtils.clear(getModelSlotLower(), getModelSlotUpper(clipboard.getSize()));
        WorldEditUtils.paste(clipboard, start);
    }

    public void removeModelArena() throws Exception {
        Vector size = readSchematicSizeOrNull();
        WorldEditUtils.clear(getModelSlotLower(), getModelSlotUpper(size));
    }

    Vector getModelSlotLower() {
        Vector start = getModelArenaLocation();
        return new Vector(start.getBlockX(), 0, start.getBlockZ());
    }

    Vector getModelSlotUpper(Vector schematicSize) {
        Vector start = getModelArenaLocation();
        int sizeZ = schematicSize != null ? schematicSize.getBlockZ() : 0;
        int clearZ = Math.max(ArenaGrid.GRID_SPACING_Z, sizeZ);

        // Clamp X strictly to this schematic's dedicated GRID_SPACING_X strip so
        // clearing can never bleed into an adjacent model arena slot.
        return new Vector(
            start.getBlockX() + ArenaGrid.GRID_SPACING_X - 1,
            255,
            start.getBlockZ() + clearZ - 1
        );
    }

    private Vector readSchematicSizeOrNull() {
        File file = getSchematicFile();
        if (!file.exists()) {
            return null;
        }

        try {
            return WorldEditUtils.readSchematicSize(this);
        } catch (Exception ex) {
            return null;
        }
    }

    public boolean isEventBound() {
        return eventName != null && !eventName.trim().isEmpty();
    }

    public EventType getEventType() {
        if (isEventBound()) {
            EventType type = EventType.byId(eventName);
            return type != null && type.usesDedicatedArena() ? type : null;
        }
        return null;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ArenaSchematic && ((ArenaSchematic) o).name.equals(name);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    public boolean isEnabled() {
        return enabled;
    }
}
