package eu.bcz.micetpvp.preference;

import com.mongodb.client.*;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.duel.DuelInvite;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.party.replay.PartyReplayData;
import eu.bcz.micetpvp.rematch.RematchData;
import org.junit.*;
import sun.misc.Unsafe;
import java.lang.reflect.*;
import java.util.*;
import static org.junit.Assert.*;

public class MapAllocationRulesTest {
    private Object previousPlugin;
    private KitType kit;
    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }
    private static <T> T allocate(Class<T> type) throws Exception {
        Unsafe unsafe = (Unsafe) field(Unsafe.class, "theUnsafe").get(null);
        return type.cast(unsafe.allocateInstance(type));
    }
    @Before public void setup() throws Exception {
        previousPlugin = field(MicetPvP.class, "instance").get(null);
        MicetPvP plugin = allocate(MicetPvP.class);
        Object cursor = Proxy.newProxyInstance(MongoCursor.class.getClassLoader(), new Class<?>[]{MongoCursor.class}, (p, m, a) -> false);
        Object iterable = Proxy.newProxyInstance(FindIterable.class.getClassLoader(), new Class<?>[]{FindIterable.class}, (p, m, a) -> cursor);
        Object collection = Proxy.newProxyInstance(MongoCollection.class.getClassLoader(), new Class<?>[]{MongoCollection.class}, (p, m, a) -> iterable);
        Object database = Proxy.newProxyInstance(MongoDatabase.class.getClassLoader(), new Class<?>[]{MongoDatabase.class}, (p, m, a) -> collection);
        field(MicetPvP.class, "mongoDatabase").set(plugin, database);
        field(MicetPvP.class, "instance").set(null, plugin);
        kit = new KitType("NODEBUFF");
    }
    @After public void cleanup() throws Exception { field(MicetPvP.class, "instance").set(null, previousPlugin); }
    private ArenaSchematic arena(String name) {
        ArenaSchematic schematic = new ArenaSchematic(name); schematic.setEnabled(true); return schematic;
    }
    @Test public void availabilityRequiresEnabledModeAndParticipantCapacity() {
        ArenaSchematic arena = arena("a"); arena.setMinPlayerCount(4); arena.setMaxPlayerCount(8);
        assertFalse(MatchHandler.isEligibleSchematic(kit, arena, 2));
        assertTrue(MatchHandler.isEligibleSchematic(kit, arena, 4));
        assertFalse(MatchHandler.isEligibleSchematic(kit, arena, 10));
        assertTrue("Settings editor ignores current roster size", MatchHandler.isEligibleSchematic(kit, arena, -1));
        arena.setEnabled(false); assertFalse(MatchHandler.isEligibleSchematic(kit, arena, -1));
        arena.setEnabled(true); arena.setSumoOnly(true); assertFalse(MatchHandler.isEligibleSchematic(kit, arena, 4));
        assertTrue(MatchHandler.isEligibleSchematic(new KitType("SUMO"), arena, 4));
        arena.setSumoOnly(false); arena.setTeamFightsOnly(true);
        assertFalse(MatchHandler.isEligibleSchematic(kit, arena, 4));
        assertTrue(MatchHandler.isEligibleSchematic(KitType.teamFight, arena, 4));
    }
    @Test public void allocationCannotEscapeRangeAndQueuesUseUnrestrictedDefaults() {
        ArenaSchematic selected = arena("selected"), outside = arena("outside");
        Set<String> range = Collections.singleton("selected");
        assertTrue(MatchHandler.canAllocateSchematic(kit, selected, 2, false, range));
        assertFalse(MatchHandler.canAllocateSchematic(kit, outside, 2, false, range));
        selected.setEnabled(false);
        assertFalse(MatchHandler.canAllocateSchematic(kit, selected, 2, false, range));
        assertFalse(MatchHandler.canAllocateSchematic(kit, outside, 2, false, range));
        assertTrue(MatchHandler.canAllocateSchematic(kit, outside, 2, false, null));
        outside.setSupportsRanked(true);
        assertTrue(MatchHandler.canAllocateSchematic(kit, outside, 2, true, MatchContext.GENERIC.getMapRange()));
        assertFalse(MatchHandler.canAllocateSchematic(kit, outside, 2, false, Collections.emptySet()));
    }
    @Test public void boxingOnlyUsesDedicatedMapsForAllVariantIds() {
        ArenaSchematic shared = arena("legacy"), dedicated = arena("boxing");
        dedicated.setBoxingOnly(true);
        for (String id : Arrays.asList("BOXING", "Boxing", "boxing_speed", "CLASSIC_BOXING")) {
            KitType boxing = new KitType(id);
            assertFalse(MatchHandler.isEligibleSchematic(boxing, shared, 2));
            assertTrue(MatchHandler.isEligibleSchematic(boxing, dedicated, 2));
            assertFalse(MatchHandler.canAllocateSchematic(boxing, shared, 2, false, Collections.singleton("legacy")));
            assertFalse(MatchHandler.canAllocateSchematic(boxing, dedicated, 2, false, Collections.singleton("legacy")));
            assertTrue(MatchHandler.canAllocateSchematic(boxing, dedicated, 2, false, Collections.singleton("boxing")));
            assertFalse(MatchHandler.canAllocateSchematic(boxing, shared, 2, false, null));
        }
        assertFalse(MatchHandler.isEligibleSchematic(kit, dedicated, 2));
        assertTrue(MatchHandler.isEligibleSchematic(kit, shared, 2));
        assertFalse(MatchHandler.isEligibleSchematic(new KitType("NOMISPLACE"), dedicated, 2));
    }
    @Test public void boxingCompatibilityStillRespectsDedicatedRulesCapacityAndEnabledState() {
        KitType boxing = new KitType("boxing_speed");
        ArenaSchematic schematic = arena("a");
        schematic.setSumoOnly(true); assertFalse(MatchHandler.isEligibleSchematic(boxing, schematic, 2));
        schematic.setSumoOnly(false); schematic.setTeamFightsOnly(true);
        assertFalse(MatchHandler.isEligibleSchematic(boxing, schematic, 2));
        schematic.setTeamFightsOnly(false); schematic.setBoxingOnly(true); schematic.setMaxPlayerCount(2);
        assertFalse(MatchHandler.isEligibleSchematic(boxing, schematic, 4));
        schematic.setEnabled(false); assertFalse(MatchHandler.isEligibleSchematic(boxing, schematic, 2));
    }
    @Test public void invitationAndBothReplayModelsKeepSnapshot() throws Exception {
        Set<String> input = new LinkedHashSet<>(Arrays.asList("a", "b"));
        UUID sender = UUID.randomUUID(), target = UUID.randomUUID();
        DuelInvite<UUID> invite = new DuelInvite<UUID>(sender, target, kit, input) {};
        MatchContext context = new MatchContext(MatchKind.GENERIC).withMapRange(input);
        Match match = allocate(Match.class);
        field(Match.class, "context").set(match, context); field(Match.class, "kitType").set(match, kit);
        field(Match.class, "teams").set(match, Collections.emptyList());
        PartyReplayData partyReplay = new PartyReplayData(match);
        Constructor<RematchData> constructor = RematchData.class.getDeclaredConstructor(UUID.class, UUID.class,
                KitType.class, int.class, String.class, Set.class); constructor.setAccessible(true);
        RematchData soloReplay = constructor.newInstance(sender, target, kit, 30, "a", match.getMapRange());
        input.clear(); input.add("outside");
        Set<String> expected = new LinkedHashSet<>(Arrays.asList("a", "b"));
        assertEquals(expected, invite.getMapRange()); assertEquals(expected, match.getMapRange());
        assertEquals(expected, partyReplay.getContext().getMapRange()); assertEquals(expected, soloReplay.getMapRange());
    }

    @Test public void newModesEnforceDedicatedMapsAndKeepTopFightAndBedFightIsolated() {
        ArenaSchematic shared = arena("shared");
        ArenaSchematic bed = arena("bed"); bed.setBedFightOnly(true);
        ArenaSchematic top = arena("top"); top.setTopFightOnly(true);
        ArenaSchematic fbf = arena("fbf"); fbf.setFireballFightOnly(true);
        ArenaSchematic block = arena("block"); block.setBlockFightOnly(true);
        ArenaSchematic emerald = arena("emerald"); emerald.setEmeraldRushOnly(true);
        ArenaSchematic sky = arena("sky"); sky.setSkyWarsOnly(true);

        KitType fbfKit = new KitType("FireballFight");
        KitType placementKit = new KitType("PLACEMENT");
        KitType emeraldKit = new KitType("EmeraldRush");
        KitType skyKit = new KitType("SkyWars");
        KitType topKit = new KitType("TopFight");
        KitType bedKit = new KitType("BedFight");

        assertTrue(MatchHandler.isEligibleSchematic(fbfKit, fbf, 2));
        assertFalse(MatchHandler.isEligibleSchematic(fbfKit, bed, 2));
        assertFalse(MatchHandler.isEligibleSchematic(fbfKit, shared, 2));
        assertFalse(MatchHandler.isEligibleSchematic(bedKit, fbf, 2));

        assertTrue(MatchHandler.isEligibleSchematic(placementKit, block, 2));
        assertFalse(MatchHandler.isEligibleSchematic(placementKit, top, 2));
        assertFalse(MatchHandler.isEligibleSchematic(topKit, block, 2));
        assertTrue(MatchHandler.isEligibleSchematic(topKit, top, 2));

        assertTrue(MatchHandler.isEligibleSchematic(emeraldKit, emerald, 2));
        assertFalse(MatchHandler.isEligibleSchematic(emeraldKit, shared, 2));
        assertFalse(MatchHandler.isEligibleSchematic(kit, emerald, 2));

        assertTrue(MatchHandler.isEligibleSchematic(skyKit, sky, 2));
        assertFalse(MatchHandler.isEligibleSchematic(skyKit, shared, 2));
        assertFalse(MatchHandler.isEligibleSchematic(kit, sky, 2));

        ArenaSchematic finalUhc = arena("finalUhc");
        finalUhc.setFinalUhcOnly(true);
        KitType finalUhcKit = new KitType("FinalUHC");
        assertTrue(MatchHandler.isEligibleSchematic(finalUhcKit, finalUhc, 2));
        assertFalse(MatchHandler.isEligibleSchematic(finalUhcKit, shared, 2));
        assertFalse(MatchHandler.isEligibleSchematic(kit, finalUhc, 2));
    }
}
