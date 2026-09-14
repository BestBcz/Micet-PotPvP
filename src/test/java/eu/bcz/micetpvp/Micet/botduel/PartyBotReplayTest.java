package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.match.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class PartyBotReplayTest {
    @Test public void replayUsesFreshBotAndPreservesBothHumanTeams() {
        UUID owner = UUID.randomUUID(), teammate = UUID.randomUUID(), other = UUID.randomUUID();
        List<List<UUID>> teams = Arrays.asList(Arrays.asList(owner, teammate), Collections.singletonList(other));
        MatchContext context = new MatchContext(MatchKind.PARTY_TEAM_SPLIT_WITH_BOT,
                teams, BotDifficulty.NORMAL, 0, 1, 1);
        UUID firstBot = UUID.randomUUID(), replayBot = UUID.randomUUID();
        PendingBotMatch first = request(owner, context, firstBot);
        PendingBotMatch replay = request(owner, context, replayBot);
        assertEquals(first.buildTeams().get(0).getAllMembers(), replay.buildTeams().get(0).getAllMembers());
        assertEquals(new HashSet<>(Arrays.asList(other, replayBot)), replay.buildTeams().get(1).getAllMembers());
        assertFalse(replay.buildTeams().get(1).getAllMembers().contains(firstBot));
        assertTrue(context.isBotParticipant(replayBot));
        assertFalse(context.isBotParticipant(owner));
    }

    @Test public void soloHumanIsNotClassifiedAsBot() {
        UUID human = UUID.randomUUID();
        MatchContext context = new MatchContext(MatchKind.BOT_DUEL,
                Arrays.asList(Collections.singleton(human), Collections.emptySet()), BotDifficulty.NORMAL, 80, 1, 1);
        assertFalse(context.isPartyReplayable());
        assertTrue(context.isBotMatch());
        assertFalse(context.isBotParticipant(human));
        assertTrue(context.isBotParticipant(UUID.randomUUID()));
    }

    private PendingBotMatch request(UUID owner, MatchContext context, UUID bot) {
        PendingBotMatch pending = new PendingBotMatch(owner, "NODEBUFF", context.getDifficulty(), context.getLatencyMillis(),
                context.getHumanTeams(), context.getBotTeamIndex(), context.getBotCount(), false, "Party Replay");
        pending.setContext(context);
        PendingBotDuel request = new PendingBotDuel(owner, "NODEBUFF", context.getDifficulty(), 0, UUID.randomUUID().toString());
        assertTrue(pending.addOutstandingRequest(request));
        assertTrue(pending.addConnectedBot(bot, request));
        assertTrue(pending.isComplete());
        return pending;
    }
}
