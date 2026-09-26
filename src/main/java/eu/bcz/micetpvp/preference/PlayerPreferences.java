package eu.bcz.micetpvp.preference;

import java.util.*;

/** Immutable database and request snapshot. Missing modes mean select all. */
public final class PlayerPreferences {
    private final Map<String, Set<String>> maps;
    private final Set<String> hiddenModes;
    private final int latency;
    private final boolean showLatency;

    public PlayerPreferences() { this(Collections.emptyMap(), Collections.emptySet(), 0, true); }
    public PlayerPreferences(Map<String, Set<String>> maps, Set<String> hiddenModes, int latency, boolean showLatency) {
        if (latency < 0 || latency > 1000) throw new IllegalArgumentException("Latency must be 0–1000ms");
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        maps.forEach((id, names) -> copy.put(id, snapshot(names)));
        this.maps = Collections.unmodifiableMap(copy);
        this.hiddenModes = snapshot(hiddenModes);
        this.latency = latency;
        this.showLatency = showLatency;
    }
    public static Set<String> snapshot(Set<String> names) {
        return names == null ? null : Collections.unmodifiableSet(new LinkedHashSet<>(names));
    }
    public Map<String, Set<String>> getMaps() { return maps; }
    public Set<String> getHiddenModes() { return hiddenModes; }
    public int getLatency() { return latency; }
    public boolean isShowLatency() { return showLatency; }
    public Set<String> selection(String mode, Set<String> available) {
        Set<String> result = new LinkedHashSet<>(maps.getOrDefault(mode, available));
        result.retainAll(available);
        return result;
    }
    public PlayerPreferences withMaps(String mode, Set<String> names, boolean hidden) {
        Map<String, Set<String>> copy = new LinkedHashMap<>(maps);
        copy.put(mode, names);
        Set<String> hiddenCopy = new LinkedHashSet<>(hiddenModes);
        if (hidden) hiddenCopy.add(mode); else hiddenCopy.remove(mode);
        return new PlayerPreferences(copy, hiddenCopy, latency, showLatency);
    }
    public PlayerPreferences withLatency(int value, boolean show) {
        return new PlayerPreferences(maps, hiddenModes, value, show);
    }
}
