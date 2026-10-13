package eu.bcz.micetpvp.tab;

import java.util.Arrays;
import java.util.List;

/** Immutable, preformatted frame published from the main thread to qLib. */
final class TabFrame {
    static final int WIDTH = 3;
    static final int HEIGHT = 20;
    static final int ROSTER_FIRST = 9;
    static final int ROSTER_LAST = 17;
    static final int PAGE_SIZE = (ROSTER_LAST - ROSTER_FIRST + 1) * WIDTH;

    final boolean modern;
    final String header;
    final String footer;
    private final String[][] cells;
    private final int[][] pings;

    private TabFrame(Builder builder) {
        modern = builder.modern;
        header = modern ? TabText.BRAND : "";
        footer = modern ? "&b" + builder.settings.address + "     &fQQ群: &b" + builder.settings.qqGroup : "";
        cells = new String[WIDTH][];
        pings = new int[WIDTH][];
        for (int x = 0; x < WIDTH; x++) {
            cells[x] = builder.cells[x].clone();
            pings[x] = builder.pings[x].clone();
        }
    }

    String text(int x, int y) { return cells[x][y]; }
    int ping(int x, int y) { return pings[x][y]; }

    static int pageIndex(int count, int capacity, long elapsed, long pageMillis) {
        int pages = Math.max(1, (int) Math.ceil(count / (double) capacity));
        return (int) ((Math.max(0, elapsed) / pageMillis) % pages);
    }

    static final class Entry {
        final String name;
        final int ping;
        final boolean self;

        Entry(String name, int ping, boolean self) {
            this.name = name;
            this.ping = ping;
            this.self = self;
        }
    }

    static final class Builder {
        private final boolean modern;
        private final TablistSettings settings;
        private final String[][] cells = new String[WIDTH][HEIGHT];
        private final int[][] pings = new int[WIDTH][HEIGHT];

        Builder(boolean modern, TablistSettings settings) {
            this.modern = modern;
            this.settings = settings;
            for (int x = 0; x < WIDTH; x++) {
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
            int page = pageIndex(entries.size(), PAGE_SIZE, elapsed, settings.pageMillis);
            int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            set(0, 8, TabText.online(entries.size()));
            if (pages > 1) set(2, 8, TabText.stat("Page", (page + 1) + "/" + pages));
            int start = page * PAGE_SIZE;
            for (int i = 0; i < PAGE_SIZE && start + i < entries.size(); i++) {
                Entry entry = entries.get(start + i);
                int x = i % WIDTH;
                int y = ROSTER_FIRST + i / WIDTH;
                set(x, y, (entry.self ? "&b&l" : "&f") + TabText.plain(entry.name));
                pings[x][y] = entry.ping;
            }
            return this;
        }

        TabFrame build() { return new TabFrame(this); }
    }
}
