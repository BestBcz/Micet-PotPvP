package eu.bcz.micetpvp.preference;

import com.qrakn.morpheus.game.event.GameEvent;
import eu.bcz.micetpvp.arena.ArenaSchematic;
import eu.bcz.micetpvp.arena.menu.manageschematic.ManageEventsMenu;
import eu.bcz.micetpvp.match.*;
import eu.bcz.micetpvp.testutil.PostMatchFixture;
import eu.revils.revilspvp.kt.menu.Button;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.junit.*;
import java.util.*;

import static eu.bcz.micetpvp.testutil.MatchFixtures.*;
import static org.junit.Assert.*;

public class EventArenaIsolationTest {
    private PostMatchFixture f;
    @Before public void setup() throws Exception { f = new PostMatchFixture(); }
    @After public void cleanup() throws Exception { if (f != null) f.close(); }

    @Test public void validAndInvalidBindingsAreExcludedFromBothMenusAndAllocation() throws Exception {
        for (String name : Arrays.asList(GameEvent.getEvents().get(0).getName(), "removed-event")) {
            ArenaSchematic schematic = schematic("bound"); schematic.setEventName(name);
            schematic.setSupportsRanked(true);
            assertTrue(schematic.isEventBound());
            schematic.getEvent(); schematic.getEvent();
            assertEquals(name, schematic.getEventName());
            assertFalse(MatchHandler.canUseSchematic(f.kit, schematic));
            assertFalse(MatchHandler.isEligibleSchematic(f.kit, schematic, -1));
            for (boolean ranked : new boolean[]{false, true}) {
                assertFalse(MatchHandler.canAllocateSchematic(f.kit, schematic, 2, ranked, null));
                assertFalse(MatchHandler.canAllocateSchematic(f.kit, schematic, 2, ranked, Collections.singleton("bound")));
            }
        }
        ArenaSchematic normal = schematic("normal"); normal.setEventName("   ");
        assertFalse(normal.isEventBound());
        assertTrue(MatchHandler.isEligibleSchematic(f.kit, normal, 2));
    }

    @Test public void aRangeThatBecameEventOnlyCannotFallBackToAnOutsideArena() throws Exception {
        ArenaSchematic selected = schematic("selected"), outside = schematic("outside");
        Set<String> range = Collections.singleton("selected");
        assertTrue(MatchHandler.canAllocateSchematic(f.kit, selected, 2, false, range));
        selected.setEventName("removed-event");
        assertFalse(MatchHandler.canAllocateSchematic(f.kit, selected, 2, false, range));
        assertFalse(MatchHandler.canAllocateSchematic(f.kit, outside, 2, false, range));
        assertFalse(MatchHandler.isEligibleSchematic(f.kit, selected, 2));
        assertTrue(MatchHandler.isEligibleSchematic(f.kit, outside, 2));
    }

    @Test public void eventsKeepTheirOwnAllocationAndAnInvalidBindingCanBeExplicitlyCleared() throws Exception {
        GameEvent event = GameEvent.getEvents().get(0);
        ArenaSchematic schematic = schematic("event-map"); schematic.setEventName(event.getName());
        // This is the predicate used by the Morpheus GameStartTask.
        assertTrue(schematic.isEnabled() && schematic.getEvent() == event);
        assertFalse(MatchHandler.isEligibleSchematic(f.kit, schematic, 2));
        schematic.setEventName("removed-event");
        assertNull(schematic.getEvent()); assertTrue(schematic.isEventBound());
        Player admin = f.player("Admin", 0);
        Button clear = new ManageEventsMenu(schematic).getButtons(admin).values().stream()
                .filter(button -> button.getName(admin).contains("解除活动绑定")).findFirst().get();
        clear.clicked(admin, 0, ClickType.LEFT, null);
        assertFalse(schematic.isEventBound()); assertNull(schematic.getEventName());
        assertTrue(MatchHandler.isEligibleSchematic(f.kit, schematic, 2));
        assertTrue(MatchHandler.canAllocateSchematic(f.kit, schematic, 2, false, null));
    }

    private ArenaSchematic schematic(String name) {
        ArenaSchematic schematic = new ArenaSchematic(name); schematic.setEnabled(true); return schematic;
    }

}
