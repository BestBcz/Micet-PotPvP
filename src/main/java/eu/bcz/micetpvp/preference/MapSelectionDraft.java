package eu.bcz.micetpvp.preference;
import java.util.*;
/** All pages share this draft; only confirm produces a new preference snapshot. */
public final class MapSelectionDraft {
    public static final int PAGE_SIZE = 36;
    private final String mode;
    private final Set<String> selected;
    private boolean hidden;
    public MapSelectionDraft(PlayerPreferences preferences, String mode, Set<String> available) {
        this.mode = mode; selected = preferences.selection(mode, available);
        hidden = preferences.getHiddenModes().contains(mode);
    }
    public boolean contains(String map) { return selected.contains(map); }
    public void toggle(String map) { if (!selected.remove(map)) selected.add(map); }
    public void selectAll(Set<String> available) { selected.addAll(available); }
    public void clear() { selected.clear(); }
    public boolean isHidden() { return hidden; }
    public void toggleHidden() { hidden = !hidden; }
    public Set<String> range(Set<String> available) {
        Set<String> range = new LinkedHashSet<>(selected); range.retainAll(available);
        return PlayerPreferences.snapshot(range);
    }
    public PlayerPreferences confirm(PlayerPreferences preferences, Set<String> available) {
        Set<String> range = range(available);
        if (range.isEmpty()) throw new IllegalStateException("Select at least one valid map");
        return preferences.withMaps(mode, range, hidden);
    }
    public static List<String> page(Set<String> available, int page) {
        List<String> sorted = new ArrayList<>(available); Collections.sort(sorted);
        int start = Math.min(sorted.size(), Math.max(0, page) * PAGE_SIZE);
        return Collections.unmodifiableList(sorted.subList(start, Math.min(sorted.size(), start + PAGE_SIZE)));
    }
}
