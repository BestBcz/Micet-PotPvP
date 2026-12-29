package eu.bcz.micetpvp.mode.shared;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.util.hologram.HologramService;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Own all labels belonging to a match so ending a round always removes them. */
public final class MatchHologramHelper {
    private final Set<Handle> activeHandles = new HashSet<>();

    public Handle create(Location location, String... lines) {
        MicetPvP plugin = MicetPvP.getInstance();
        if (location == null || location.getWorld() == null || lines == null || lines.length == 0
                || plugin == null || plugin.getHologramService() == null) {
            return Handle.NOOP;
        }
        Handle handle = new Handle(this, plugin.getHologramService().create(location, Arrays.asList(lines)));
        activeHandles.add(handle);
        return handle;
    }

    public void clearAll() {
        for (Handle handle : new ArrayList<>(activeHandles)) handle.delete();
    }

    public static final class Handle {
        public static final Handle NOOP = new Handle(null, null);

        private final MatchHologramHelper owner;
        private final HologramService.Display display;

        private Handle(MatchHologramHelper owner, HologramService.Display display) {
            this.owner = owner;
            this.display = display;
        }

        public void setLine(int index, String text) {
            if (display != null) display.setLine(index, text);
        }

        public void teleport(Location location) {
            if (display != null) display.teleport(location);
        }

        public void delete() {
            if (owner != null && owner.activeHandles.remove(this)) display.delete();
        }
    }
}
