package eu.bcz.micetpvp.tab;

import org.bukkit.ChatColor;

final class TabText {
    static final String BRAND = "&b&lMicet &f&lREv2";

    private TabText() { }

    static String plain(String text) {
        return text == null ? "--" : ChatColor.stripColor(
                ChatColor.translateAlternateColorCodes('&', text)).replace('\n', ' ').replace('\r', ' ');
    }

    static String stat(String label, Object value) {
        return "&f" + label + ": &b" + value;
    }

    static String online(int count) {
        return "&b&lOnline&f: &b" + count;
    }

    static String title(String text) {
        return "&b&l" + plain(text);
    }

    /**
     * qLib splits at 16 characters, carries the prefix's formatting into the
     * suffix, and keeps at most 14 suffix characters. Account for all three
     * constraints before sending a cell, including bold and split color codes.
     */
    static String cell(String text) {
        String colored = ChatColor.translateAlternateColorCodes('&', text == null ? "" : text)
                .replace('\n', ' ').replace('\r', ' ');
        if (fits(colored)) return colored;
        String shortened = colored;
        do {
            shortened = dropLastToken(shortened);
        } while (!shortened.isEmpty() && !fits(shortened + "..."));
        return shortened + "...";
    }

    static boolean fits(String text) {
        if (text.endsWith("\u00a7")) return false;
        if (text.length() <= 16) return true;
        int split = text.charAt(15) == '\u00a7' ? 15 : 16;
        if (Character.isHighSurrogate(text.charAt(split - 1)) && Character.isLowSurrogate(text.charAt(split))) return false;
        String prefix = text.substring(0, split);
        String suffix = text.substring(split);
        String colors = ChatColor.getLastColors(prefix);
        return suffix.length() <= 14 && suffix.length() + (colors.isEmpty() ? 2 : colors.length()) <= 16;
    }

    private static String dropLastToken(String text) {
        if (text.isEmpty()) return text;
        int end = text.offsetByCodePoints(text.length(), -1);
        if (end > 0 && text.charAt(end - 1) == '\u00a7') end--;
        return text.substring(0, end);
    }
}
