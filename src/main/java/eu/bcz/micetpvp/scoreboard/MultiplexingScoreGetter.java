package eu.bcz.micetpvp.scoreboard;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.event.EventManager;
import eu.bcz.micetpvp.event.EventSession;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.setting.Setting;
import eu.bcz.micetpvp.setting.SettingHandler;
import net.frozenorb.qlib.scoreboard.ScoreGetter;
import net.frozenorb.qlib.util.LinkedList;
import org.bukkit.entity.Player;

import java.util.function.BiConsumer;

final class MultiplexingScoreGetter implements ScoreGetter {

    private final BiConsumer<Player, LinkedList<String>> matchScoreGetter;
    private final BiConsumer<Player, LinkedList<String>> lobbyScoreGetter;
    private final BiConsumer<Player, LinkedList<String>> gameScoreGetter;

    MultiplexingScoreGetter(
            BiConsumer<Player, LinkedList<String>> matchScoreGetter,
            BiConsumer<Player, LinkedList<String>> lobbyScoreGetter,
            BiConsumer<Player, LinkedList<String>> gameScoreGetter) {
        this.matchScoreGetter = matchScoreGetter;
        this.lobbyScoreGetter = lobbyScoreGetter;
        this.gameScoreGetter = gameScoreGetter;
    }

    @Override
    public void getScores(LinkedList<String> scores, Player player) {
        if (MicetPvP.getInstance() == null) {
            return;
        }
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        SettingHandler settingHandler = MicetPvP.getInstance().getSettingHandler();
        EventManager eventManager = MicetPvP.getInstance().getEventManager();

        if (settingHandler.getSetting(player, Setting.SHOW_SCOREBOARD)) {
            if (matchHandler.isPlayingOrSpectatingMatch(player)) {
                matchScoreGetter.accept(player, scores);
            } else {
                EventSession session = eventManager == null ? null : eventManager.getSession(player);
                if (session != null && session.isOccupyingArena()) {
                    gameScoreGetter.accept(player, scores);
                } else {
                    lobbyScoreGetter.accept(player, scores);
                }
            }
        }
    }

}
