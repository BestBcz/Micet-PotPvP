package eu.bcz.micetpvp.scoreboard;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import net.frozenorb.qlib.util.LinkedList;
import org.bukkit.entity.Player;

import java.util.function.BiConsumer;

final class GameScoreGetter implements BiConsumer<Player, LinkedList<String>> {

    @Override
    public void accept(Player player, LinkedList<String> scores) {
        EventManager eventManager = MicetPvP.getInstance().getEventManager();
        if (eventManager == null) {
            return;
        }
        EventSession session = eventManager.getSession(player);
        if (session == null || !session.isOccupyingArena()) {
            return;
        }
        scores.addAll(session.getMode().getScoreboardLines(session, player));
    }

}
