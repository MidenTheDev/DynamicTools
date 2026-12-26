package us.to.midensthings.dynamicTools.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/***
 * Every stat, by ID. The built-in stats are registered first, then addons register theirs in onLoad.
 * Stats can't be registered once DynamicTools has finished loading, as materials.yml is read with them.
 */
public class StatRegistry {
    private final Map<String, Stat> stats = new LinkedHashMap<>();
    private List<Stat> view = List.of();
    private boolean locked;

    public StatRegistry() {
        Stat.BUILT_IN.forEach(this::register);
    }

    /***
     * Registers a stat. Do this in an addon's onLoad, before registering the tool types that use it.
     * @throws IllegalArgumentException if the ID is invalid or already registered, or another stat uses the same config key
     * @throws IllegalStateException if DynamicTools has already finished loading
     */
    public void register(Stat stat) {
        if (locked) {
            throw new IllegalStateException("Stat " + stat.getId() + " was registered too late. Register stats in an addon's onLoad.");
        }
        if (!stat.getId().matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid stat ID " + stat.getId() + ", only lowercase letters, numbers and _ are allowed");
        }
        if (stats.containsKey(stat.getId())) {
            throw new IllegalArgumentException("A stat with the ID " + stat.getId() + " is already registered");
        }
        for (Stat other : stats.values()) {
            if (other.getConfigKey().equals(stat.getConfigKey())) {
                throw new IllegalArgumentException("Stat " + stat.getId() + " uses the config key " + stat.getConfigKey()
                        + ", which " + other.getId() + " already uses");
            }
        }
        stat.setIndex(stats.size());
        stats.put(stat.getId(), stat);
        view = Collections.unmodifiableList(new ArrayList<>(stats.values()));
    }

    /***
     * @return the stat with this ID (any case), or null if there isn't one
     */
    public Stat get(String id) {
        return id == null ? null : stats.get(id.toLowerCase(Locale.ROOT));
    }

    /***
     * @return every stat, in the order they were registered
     */
    public List<Stat> getStats() {
        return view;
    }

    /***
     * Stops any more stats from being registered. Called by DynamicTools once the addons have loaded.
     */
    public void lock() {
        locked = true;
    }
}
