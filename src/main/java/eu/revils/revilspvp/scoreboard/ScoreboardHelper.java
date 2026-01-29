package eu.revils.revilspvp.scoreboard;

import org.bukkit.ChatColor;
import java.util.List;

public class ScoreboardHelper {
    public static final String SEPARATOR_LINE = "&a&8&m----------------------";
    public static final String SEPARATOR_LINE_LONG = "&f&8&m----------------------";
    public static final String FOOTER = "&3Micet.cc";

    public static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public static void addSeparator(List<String> scores) {
        scores.add(SEPARATOR_LINE);
    }

    public static void addSeparatorLong(List<String> scores) {
        scores.add(SEPARATOR_LINE_LONG);
    }
}
