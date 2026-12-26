package us.to.midensthings.dynamicTools.tools;

import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.parts.PartType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/***
 * Every tool type, by ID. The built-in tool types are registered first, then addons register theirs in onLoad.
 * Tool types can't be registered once DynamicTools has finished loading, as the textures are generated from them.
 */
public class ToolTypeRegistry {
    private final Map<String, ToolType> toolTypes = new LinkedHashMap<>();
    private List<ToolType> view = List.of();
    private boolean locked;

    public ToolTypeRegistry() {
        ToolType.BUILT_IN.forEach(this::register);
    }

    /***
     * Registers a tool type. Do this in an addon's onLoad, after registering the part types and stats it uses.
     * @throws IllegalArgumentException if the ID is invalid or already registered, one of its parts or stats isn't registered,
     * or another tool type is already made from the same parts
     * @throws IllegalStateException if DynamicTools has already finished loading
     */
    public void register(ToolType toolType) {
        if (locked) {
            throw new IllegalStateException("Tool type " + toolType.getId() + " was registered too late. Register tool types in an addon's onLoad.");
        }
        if (!toolType.getId().matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid tool type ID " + toolType.getId() + ", only lowercase letters, numbers and _ are allowed");
        }
        if (toolTypes.containsKey(toolType.getId())) {
            throw new IllegalArgumentException("A tool type with the ID " + toolType.getId() + " is already registered");
        }
        for (PartType part : toolType.getParts()) {
            if (DynamicTools.getPlugin(DynamicTools.class).getPartTypeRegistry().get(part.getId()) != part) {
                throw new IllegalArgumentException("Tool type " + toolType.getId() + " uses the part type " + part.getId()
                        + ", which isn't registered. Register it first.");
            }
        }
        toolType.prepareStats(DynamicTools.getPlugin(DynamicTools.class).getStatRegistry());
        for (ToolType other : toolTypes.values()) {
            if (other.getParts().equals(toolType.getParts())) {
                throw new IllegalArgumentException("Tool type " + toolType.getId() + " is made from the same parts as " + other.getId());
            }
        }
        toolTypes.put(toolType.getId(), toolType);
        view = Collections.unmodifiableList(new ArrayList<>(toolTypes.values()));
    }

    /***
     * @return the tool type with this ID (any case, so "PICKAXE" works too), or null if there isn't one
     */
    public ToolType get(String id) {
        return id == null ? null : toolTypes.get(id.toLowerCase(Locale.ROOT));
    }

    /***
     * @return every tool type, in the order they were registered
     */
    public List<ToolType> getToolTypes() {
        return view;
    }

    /***
     * Stops any more tool types from being registered. Called by DynamicTools once the addons have loaded.
     */
    public void lock() {
        locked = true;
    }
}
