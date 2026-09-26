package eu.bcz.micetpvp.Micet.botduel;
import eu.bcz.micetpvp.match.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class MapRangeSnapshotTest {
    @Test public void pendingRequestsAndReplayContextsKeepFixedMapRange() {
        UUID owner = UUID.randomUUID(); Set<String> draft = new HashSet<>(Arrays.asList("a", "b"));
        MatchContext context = new MatchContext(MatchKind.BOT_DUEL,
                Arrays.asList(Collections.singleton(owner), Collections.emptySet()), BotDifficulty.NORMAL, 80, 1, 1).withMapRange(draft);
        PendingBotDuel bot = new PendingBotDuel(owner, "KIT", BotDifficulty.NORMAL, 80, "token", draft);
        PendingBotMatch pending = new PendingBotMatch(owner, "KIT", BotDifficulty.NORMAL, 80,
                context.getHumanTeams(), 1, 1, true, "test"); pending.setContext(context);
        draft.clear(); draft.add("outside");
        assertEquals(new HashSet<>(Arrays.asList("a", "b")), pending.getContext().getMapRange());
        assertEquals(context.getMapRange(), bot.getMapRange());
        assertEquals(context.getMapRange(), context.withMapRange(context.getMapRange()).getMapRange());
        assertNull(MatchContext.GENERIC.getMapRange());
        try { bot.getMapRange().add("outside"); fail(); } catch (UnsupportedOperationException expected) {}
    }
}
