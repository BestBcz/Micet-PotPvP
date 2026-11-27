package eu.bcz.micetpvp.tab;

import net.minecraft.util.com.mojang.authlib.GameProfile;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Immutable, preformatted frame for both supported client protocols. */
final class TabFrame {
    static final int LEGACY_WIDTH = 3;
    static final int MODERN_WIDTH = 4;
    static final int HEIGHT = 20;
    static final int ROSTER_FIRST = 9;
    static final int ROSTER_LAST = 12;

    final boolean modern;
    final int width;
    final String header;
    final String footer;
    final Map<UUID, ModernDisplay> modernDisplays;
    private final String[][] cells;
    private final int[][] pings;

    private TabFrame(Builder builder) {
        modern = builder.modern;
        width = builder.width;
        header = modern ? TabText.BRAND : "";
        footer = modern ? "&b" + builder.settings.address + "     &fQQ群: &b" + builder.settings.qqGroup : "";
        modernDisplays = builder.modernDisplays.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(builder.modernDisplays));
        cells = new String[width][];
        pings = new int[width][];
        for (int x = 0; x < width; x++) {
            cells[x] = builder.cells[x].clone();
            pings[x] = builder.pings[x].clone();
        }
    }

    String text(int x, int y) { return cells[x][y]; }
    int ping(int x, int y) { return pings[x][y]; }

    static int width(boolean modern) { return modern ? MODERN_WIDTH : LEGACY_WIDTH; }

    static int pageIndex(int count, int capacity, long elapsed, long pageMillis) {
        int pages = Math.max(1, (int) Math.ceil(count / (double) capacity));
        return (int) ((Math.max(0, elapsed) / pageMillis) % pages);
    }

    static final class Entry {
        final String name;
        final int ping;
        final String color;
        final String queueSuffix;

        Entry(String name, int ping) { this(name, ping, "&f", ""); }

        Entry(String name, int ping, String color, String queueSuffix) {
            this.name = name;
            this.ping = ping;
            this.color = color;
            this.queueSuffix = queueSuffix;
        }
    }

    static final class ModernDisplay {
        final GameProfile profile;
        final String displayName;

        ModernDisplay(GameProfile profile, String displayName) {
            this.profile = profile;
            this.displayName = displayName;
        }
    }

    static final class Builder {
        private final boolean modern;
        private final int width;
        private final TablistSettings settings;
        private final String[][] cells;
        private final int[][] pings;
        private final Map<UUID, ModernDisplay> modernDisplays = new LinkedHashMap<>();

        Builder(boolean modern, TablistSettings settings) {
            this.modern = modern;
            this.width = width(modern);
            this.settings = settings;
            cells = new String[width][HEIGHT];
            pings = new int[width][HEIGHT];
            for (int x = 0; x < width; x++) {
                Arrays.fill(cells[x], "");
                Arrays.fill(pings[x], -1);
            }
            if (!modern) {
                set(1, 0, TabText.BRAND);
                set(0, 19, "&b" + settings.address);
                set(2, 19, "&fQQ群: &b" + settings.qqGroup);
            }
        }

        Builder set(int x, int y, String text) {
            cells[x][y] = TabText.cell(text);
            return this;
        }

        Builder card(int x, String title, List<String> lines) {
            set(x, 2, TabText.title(title));
            for (int i = 0; i < Math.min(lines.size(), 5); i++) set(x, 3 + i, lines.get(i));
            return this;
        }

        Builder roster(List<Entry> entries, long elapsed) {
            return rosters(entries, java.util.Collections.emptyList(), elapsed);
        }

        Builder rosters(List<Entry> lobby, List<Entry> matches, long elapsed) {
            if (modern) return this;
            rosterGroup(lobby, elapsed, 8, "Online");
            rosterGroup(matches, elapsed, 13, "In Matches");
            return this;
        }

        private void rosterGroup(List<Entry> entries, long elapsed, int heading, String title) {
            int pageSize = (ROSTER_LAST - ROSTER_FIRST + 1) * width;
            int page = pageIndex(entries.size(), pageSize, elapsed, settings.pageMillis);
            int pages = Math.max(1, (entries.size() + pageSize - 1) / pageSize);
            set(0, heading, TabText.title(title) + "&f: &b" + entries.size());
            if (pages > 1) set(width - 1, heading, TabText.stat("Page", (page + 1) + "/" + pages));
            int start = page * pageSize;
            for (int i = 0; i < pageSize && start + i < entries.size(); i++) {
                Entry entry = entries.get(start + i);
                int x = i % width;
                int y = heading + 1 + i / width;
                String text = entry.color + TabText.plain(entry.name)
                        + (entry.queueSuffix.isEmpty() ? "" : " " + entry.queueSuffix);
                cells[x][y] = modern ? TabText.color(text) : TabText.cell(text);
                pings[x][y] = entry.ping;
            }
        }

        Builder modernDisplay(GameProfile profile, String displayName) {
            if (modern && profile != null && profile.getId() != null) {
                modernDisplays.put(profile.getId(), new ModernDisplay(profile, TabText.color(displayName)));
            }
            return this;
        }

        TabFrame build() { return new TabFrame(this); }
    }
}
