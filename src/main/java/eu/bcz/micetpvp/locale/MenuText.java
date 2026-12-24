package eu.bcz.micetpvp.locale;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.setting.Setting;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Localized translations resolved for the viewer (zh_CN default, en_US when opted in). */
public final class MenuText {
    private static final YamlConfiguration CHINESE = load("zh_CN");
    private static final YamlConfiguration ENGLISH = load("en_US");

    private MenuText() {}

    private static YamlConfiguration load(String language) {
        InputStream stream = MenuText.class.getResourceAsStream("/lang/" + language + ".yml");
        if (stream == null) throw new IllegalStateException("Missing menu language: " + language);
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            YamlConfiguration result = new YamlConfiguration();
            result.load(reader);
            return result;
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot load menu language: " + language, ex);
        }
    }

    public static boolean isEnglish(CommandSender viewer) {
        return viewer instanceof Player && isEnglish((Player) viewer);
    }

    public static boolean isEnglish(Player viewer) {
        MicetPvP plugin = MicetPvP.getInstance();
        return viewer != null && plugin != null && plugin.getSettingHandler() != null
                && plugin.getSettingHandler().getSetting(viewer, Setting.MENU_LANGUAGE_ENGLISH);
    }

    public static String text(CommandSender viewer, String key, Object... arguments) {
        return text(viewer instanceof Player ? (Player) viewer : null, key, arguments);
    }

    public static void send(CommandSender viewer, String key, Object... arguments) {
        if (viewer != null) {
            viewer.sendMessage(text(viewer, key, arguments));
        }
    }

    public static String text(Player viewer, String key, Object... arguments) {
        YamlConfiguration language = isEnglish(viewer) ? ENGLISH : CHINESE;
        String pattern = language.getString(key);
        if (pattern == null) pattern = ENGLISH.getString(key);
        if (pattern == null) throw new IllegalArgumentException("Missing menu translation: " + key);
        // One pass: placeholder-looking text in player-supplied names stays literal.
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < pattern.length();) {
            boolean replaced = false;
            for (int argument = 0; argument < arguments.length; argument++) {
                String marker = "{" + argument + "}";
                if (pattern.startsWith(marker, i)) {
                    result.append(arguments[argument]);
                    i += marker.length();
                    replaced = true;
                    break;
                }
            }
            if (!replaced) result.append(pattern.charAt(i++));
        }
        return ChatColor.translateAlternateColorCodes('&', result.toString());
    }

    public static List<String> lines(Player viewer, String... keys) {
        List<String> result = new ArrayList<>();
        for (String key : keys) result.add(key.isEmpty() ? "" : text(viewer, key));
        return result;
    }

    /** Shared menus can receive either a translation key or a custom display name. */
    public static String resolve(Player viewer, String title) {
        return title != null && ENGLISH.isString(title) ? text(viewer, title) : title;
    }
}
