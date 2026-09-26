package eu.bcz.micetpvp.preference;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class PlayerPreferencesTest {
    private Set<String> maps(String... names) { return new LinkedHashSet<>(Arrays.asList(names)); }
    @Test public void defaultsAndModeIsolation() {
        PlayerPreferences defaults = new PlayerPreferences();
        assertEquals(0, defaults.getLatency()); assertTrue(defaults.isShowLatency());
        assertEquals(maps("a", "b"), defaults.selection("NODEBUFF", maps("a", "b")));
        PlayerPreferences changed = defaults.withMaps("NODEBUFF", maps("a"), true).withLatency(80, false);
        assertEquals(maps("a"), changed.selection("NODEBUFF", maps("a", "b", "new")));
        assertEquals(maps("a", "b"), changed.selection("SUMO", maps("a", "b")));
        assertTrue(changed.getHiddenModes().contains("NODEBUFF"));
        assertFalse(changed.getHiddenModes().contains("SUMO"));
        assertTrue(defaults.getMaps().isEmpty());
    }
    @Test public void mongoRoundTripAndImmutableInputs() {
        Set<String> input = maps("a", "b");
        PlayerPreferences source = new PlayerPreferences().withMaps("KIT.with.dots", input, true).withLatency(1000, false);
        input.clear();
        PlayerPreferences loaded = MongoPreferenceRepository.decode(MongoPreferenceRepository.encode(source));
        assertEquals(source.getMaps(), loaded.getMaps()); assertEquals(source.getHiddenModes(), loaded.getHiddenModes());
        assertEquals(1000, loaded.getLatency()); assertFalse(loaded.isShowLatency());
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsLatencyOutOfRange() {
        new PlayerPreferences().withLatency(1001, true);
    }
    @Test public void crossPageDraftAndCancel() {
        Set<String> all = new LinkedHashSet<>(); for (int i = 0; i < 80; i++) all.add(String.format("map%02d", i));
        PlayerPreferences original = new PlayerPreferences();
        MapSelectionDraft draft = new MapSelectionDraft(original, "KIT", all);
        assertEquals(36, MapSelectionDraft.page(all, 0).size()); assertEquals(36, MapSelectionDraft.page(all, 1).size());
        assertEquals(8, MapSelectionDraft.page(all, 2).size());
        draft.clear(); draft.toggle("map00"); draft.toggle("map79"); draft.toggleHidden();
        assertEquals(maps("map00", "map79"), draft.range(all));
        assertTrue(original.getMaps().isEmpty()); assertTrue(original.getHiddenModes().isEmpty());
        PlayerPreferences confirmed = draft.confirm(original, all);
        assertEquals(maps("map00", "map79"), confirmed.getMaps().get("KIT"));
        assertTrue(confirmed.getHiddenModes().contains("KIT"));
        draft.selectAll(all); assertEquals(80, draft.range(all).size());
        draft.clear(); assertTrue(draft.range(all).isEmpty());
        try { draft.confirm(original, all); fail("Empty draft must not be saved"); } catch (IllegalStateException expected) {}
    }
    @Test public void hiddenRangeInvalidationNeverExpandsSelection() {
        PlayerPreferences preferences = new PlayerPreferences().withMaps("KIT", maps("deleted"), true);
        assertTrue(preferences.selection("KIT", maps("new")).isEmpty());
        MapSelectionDraft draft = new MapSelectionDraft(preferences, "KIT", maps("new"));
        assertTrue(draft.range(maps("new")).isEmpty());
        draft.toggle("new"); assertEquals(maps("new"), draft.confirm(preferences, maps("new")).getMaps().get("KIT"));
    }
}
