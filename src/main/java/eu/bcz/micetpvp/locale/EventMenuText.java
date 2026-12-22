package eu.bcz.micetpvp.locale;

import com.qrakn.morpheus.game.event.GameEvent;
import com.qrakn.morpheus.game.event.impl.brackets.BracketsGameKitParameter;
import com.qrakn.morpheus.game.event.impl.lms.LastManStandingGameKitParameter;
import com.qrakn.morpheus.game.parameter.GameParameter;
import com.qrakn.morpheus.game.parameter.GameParameterOption;
import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.entity.Player;

import java.util.Locale;

/** Presentation of built-in event values without changing their game identifiers. */
public final class EventMenuText {
    private EventMenuText() {}

    private static String eventKey(String name) {
        switch (name) {
            case "Brackets": case "Sumo": case "Skywars": case "LMS":
                return "menu.event-" + name.toLowerCase(Locale.ROOT);
            default: return null;
        }
    }

    public static String name(Player viewer, GameEvent event) {
        return name(viewer, event.getName());
    }

    public static String name(Player viewer, String name) {
        String key = eventKey(name);
        return key == null ? name : MenuText.text(viewer, key);
    }

    public static String description(Player viewer, GameEvent event) {
        String key = eventKey(event.getName());
        return key == null ? event.getDescription() : MenuText.text(viewer, key + "-description");
    }

    public static String parameterName(Player viewer, GameParameter parameter) {
        switch (parameter.getDisplayName()) {
            case "Team Size": return MenuText.text(viewer, "menu.team-size");
            case "Kit": return MenuText.text(viewer, "menu.event-kit");
            case "Type": return MenuText.text(viewer, "menu.event-type");
            default: return parameter.getDisplayName();
        }
    }

    public static String optionName(Player viewer, GameParameter parameter, GameParameterOption option) {
        if (option instanceof BracketsGameKitParameter.BracketsGameKitOption) {
            KitType kit = ((BracketsGameKitParameter.BracketsGameKitOption) option).getKit();
            return kit == null ? option.getDisplayName() : kit.getMenuDisplayName();
        }
        if (option instanceof LastManStandingGameKitParameter.LastManStandingGameKitOption) {
            KitType kit = ((LastManStandingGameKitParameter.LastManStandingGameKitOption) option).getKit();
            return kit == null ? option.getDisplayName() : kit.getMenuDisplayName();
        }
        return "Type".equals(parameter.getDisplayName()) && "Classic".equals(option.getDisplayName())
                ? MenuText.text(viewer, "menu.classic") : option.getDisplayName();
    }
}
