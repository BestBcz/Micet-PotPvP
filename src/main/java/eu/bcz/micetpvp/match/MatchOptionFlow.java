package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.builduhc.BuildUhcMode;
import eu.bcz.micetpvp.builduhc.BuildUhcRules;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.nomisplace.KbSelection;
import eu.bcz.micetpvp.nomisplace.NoMisplaceKb;
import org.bukkit.entity.Player;

/** Chooses the kit-specific option without opening a second menu for unrelated kits. */
public final class MatchOptionFlow {
    private MatchOptionFlow() {}

    public interface Selection { void selected(KbSelection kb, BuildUhcMode mode); }

    public static void choose(Player player, KitType kit, Selection callback) {
        NoMisplaceKb.choose(player, kit, kb -> BuildUhcRules.choose(player, kit,
                mode -> callback.selected(kb, mode)));
    }

    public static void chooseQueue(Player player, KitType kit, boolean ranked, boolean party, Selection callback) {
        NoMisplaceKb.chooseQueue(player, kit, ranked, party, kb -> BuildUhcRules.chooseQueue(player, kit,
                ranked, party, mode -> callback.selected(kb, mode)));
    }
}
