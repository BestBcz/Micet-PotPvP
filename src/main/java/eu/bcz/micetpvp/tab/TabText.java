package eu.bcz.micetpvp.tab;

import eu.bcz.micetpvp.MicetPvPLang;
import org.bukkit.ChatColor;

final class TabText {
    static final String BRAND = "&b&lMicet &f&l" + MicetPvPLang.REVISION;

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
     * Legacy teams split at 16 characters and carry prefix formatting into the
     * suffix. Reserve room for those color codes. Account for all three
     * constraints before sending a cell, including bold and split color codes.
     */
    static String cell(String text) {
        String colored = color(text);
        if (fits(colored)) return colored;
        String shortened = colored;
        do {
            shortened = dropLastToken(shortened);
        } while (!shortened.isEmpty() && !fits(shortened + "..."));
        return shortened + "...";
    }

    static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text)
                .replace('\n', ' ').replace('\r', ' ');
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

    static String[] split(String text) {
        if (text.length() <= 16) return new String[] {text, ""};
        int split = text.charAt(15) == '\u00a7' ? 15 : 16;
        String prefix = text.substring(0, split);
        String colors = ChatColor.getLastColors(prefix);
        return new String[] {prefix, (colors.isEmpty() ? "\u00a7r" : colors) + text.substring(split)};
    }

    private static String dropLastToken(String text) {
        if (text.isEmpty()) return text;
        int end = text.offsetByCodePoints(text.length(), -1);
        if (end > 0 && text.charAt(end - 1) == '\u00a7') end--;
        return text.substring(0, end);
    }
}
