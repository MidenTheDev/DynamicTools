package us.to.midensthings.dynamicTools.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/***
 * Every part type, by ID. The built-in part types are registered first, then addons register theirs in onLoad.
 * Part types can't be registered once DynamicTools has finished loading, as materials.yml and the textures are set up from them.
 */
public class PartTypeRegistry {
    private final Map<String, PartType> partTypes = new LinkedHashMap<>();
    private List<PartType> view = List.of();
    private boolean locked;

    public PartTypeRegistry() {
        PartType.BUILT_IN.forEach(this::register);
    }

    /***
     * Registers a part type. Do this in an addon's onLoad, before materials.yml is loaded.
     * @throws IllegalArgumentException if the ID is invalid or already registered
     * @throws IllegalStateException if DynamicTools has already finished loading
     */
    public void register(PartType partType) {
        if (locked) {
            throw new IllegalStateException("Part type " + partType.getId() + " was registered too late. Register part types in an addon's onLoad.");
        }
        if (!partType.getId().matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid part type ID " + partType.getId() + ", only lowercase letters, numbers and _ are allowed");
        }
        if (partTypes.containsKey(partType.getId())) {
            throw new IllegalArgumentException("A part type with the ID " + partType.getId() + " is already registered");
        }
        partTypes.put(partType.getId(), partType);
        view = Collections.unmodifiableList(new ArrayList<>(partTypes.values()));
    }

    /***
     * @return the part type with this ID (any case, so "PICKAXE_HEAD" works too), or null if there isn't one
     */
    public PartType get(String id) {
        return id == null ? null : partTypes.get(id.toLowerCase(Locale.ROOT));
    }

    /***
     * @return every part type, in the order they were registered
     */
    public List<PartType> getPartTypes() {
        return view;
    }

    /***
     * Stops any more part types from being registered. Called by DynamicTools once the addons have loaded.
     */
    public void lock() {
        locked = true;
    }
}
