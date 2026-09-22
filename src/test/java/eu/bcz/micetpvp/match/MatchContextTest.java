package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.replay.PartyReplayData;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import org.bukkit.DyeColor;
import org.junit.Test;
import sun.misc.Unsafe;
import java.lang.reflect.Field;
import java.util.*;
import static org.junit.Assert.*;

public class MatchContextTest {
    private static <T> T allocate(Class<T> type) throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true);
        return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
    }
    private static void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); field.set(object, value);
    }

    @Test public void rosterIdentitySurvivesLeaderChangeButSnapshotDoesNotMutate() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), id = UUID.randomUUID();
        Party party = allocate(Party.class);
        Set<UUID> members = new LinkedHashSet<>(Arrays.asList(a, b));
        set(party, "partyId", id); set(party, "members", members); set(party, "leader", a);
        MatchContext context = new MatchContext(MatchKind.PARTY_FFA, party);
        set(party, "leader", b);
        assertTrue(context.matchesParty(party));
        assertTrue(context.isPartyFfa());
        assertEquals(members, context.getRosters().get(id));
        members.remove(a);
        assertEquals(2, context.getRosters().get(id).size());
        assertFalse(context.getRosters().get(id).equals(members));
        assertFalse(context.matchesParty(party));
        members.add(a);
        set(party, "rosterVersion", 1L);
        assertFalse("Leaving and rejoining must not revive the previous replay", context.matchesParty(party));
    }

    @Test public void botReplayKeepsHumanTeamPlacementAndConfiguration() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        List<UUID> one = new ArrayList<>(Collections.singleton(a));
        MatchContext context = new MatchContext(MatchKind.PARTY_TEAM_SPLIT_WITH_BOT,
                Arrays.asList(one, Collections.singleton(b)), BotDifficulty.NORMAL, 70, 1, 1);
        one.clear();
        assertEquals(Collections.singletonList(a), context.getHumanTeams().get(0));
        assertEquals(Collections.singletonList(b), context.getHumanTeams().get(1));
        assertEquals(1, context.getBotTeamIndex());
        assertEquals(1, context.getBotCount());
        assertEquals(70, context.getLatencyMillis());
    }

    @Test public void paletteKeepsBlueRedAndWrapsForLargeFfa() throws Exception {
        Match match = allocate(Match.class);
        List<MatchTeam> teams = new ArrayList<>();
        for (int i = 0; i < 18; i++) teams.add(new MatchTeam(UUID.randomUUID()));
        set(match, "teams", teams);
        assertEquals(DyeColor.BLUE, TeamKitColorUtils.getTeamDyeColor(match, teams.get(0)));
        assertEquals(DyeColor.RED, TeamKitColorUtils.getTeamDyeColor(match, teams.get(1)));
        assertEquals(DyeColor.GREEN, TeamKitColorUtils.getTeamDyeColor(match, teams.get(2)));
        assertEquals(DyeColor.CYAN, TeamKitColorUtils.getTeamDyeColor(match, teams.get(3)));
        assertEquals(DyeColor.BLUE, TeamKitColorUtils.getTeamDyeColor(match, teams.get(16)));
        assertEquals(DyeColor.GREEN.getColor(), TeamKitColorUtils.getTeamLeatherColor(match, teams.get(2)));
    }
}
