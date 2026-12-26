package us.to.midensthings.dynamicTools.resourcepack;

import com.google.gson.JsonObject;

import java.util.Map;

/***
 * Builds the item model of one tool from the models of its model states, for tools that change how they look while
 * they're used, like a bow being pulled. DynamicTools generates a model for every model state of every combination of
 * materials (see ToolType.Builder.modelState), and this puts them together into an item model, e.g. a
 * minecraft:condition on minecraft:using_item. See the vanilla bow's item model definition for an example.
 */
@FunctionalInterface
public interface ItemModelTemplate {

    /***
     * Shows the default model and nothing else, which is what tool types without model states use
     */
    ItemModelTemplate DEFAULT = models -> models.get(ResourcePackGenerator.DEFAULT_STATE);

    /***
     * @param models a minecraft:model reference ({"type": "minecraft:model", "model": "..."}) for each model state, by
     *               name, and for the default model under ResourcePackGenerator.DEFAULT_STATE. Each call gets new objects,
     *               so they can be put straight into the result.
     * @return the item model, which can be any item model type
     */
    JsonObject build(Map<String, JsonObject> models);
}
