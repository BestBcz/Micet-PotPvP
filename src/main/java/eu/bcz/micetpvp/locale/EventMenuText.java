package eu.bcz.micetpvp.locale;

import eu.bcz.micetpvp.event.EventType;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;

/** Presentation helper for unified EventType values without changing their persisted IDs. */
public final class EventMenuText {

    private EventMenuText() {
    }

    private static String eventKey(String name) {
        if (name == null) {
            return null;
        }
        switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "brackets":
            case "sumo":
            case "skywars":
            case "lms":
            case "tournament":
                return "menu.event-" + name.trim().toLowerCase(Locale.ROOT);
            default:
                return null;
        }
    }

    public static String name(CommandSender viewer, EventType type) {
        return type == null ? "" : name(viewer, type.getId());
    }

    public static String name(Player viewer, EventType type) {
        return type == null ? "" : name((CommandSender) viewer, type.getId());
    }

    public static String name(CommandSender viewer, String name) {
        String key = eventKey(name);
        return key == null ? name : MenuText.text(viewer, key);
    }

    public static String description(Player viewer, EventType type) {
        if (type == null) {
            return "";
        }
        return MenuText.text(viewer, type.getMenuDescriptionKey());
    }

    public static String skywarsTypeName(Player viewer, String typeName) {
        if ("Classic".equalsIgnoreCase(typeName)) {
            return MenuText.text(viewer, "menu.classic");
        }
        return typeName == null ? "" : typeName;
    }
}
