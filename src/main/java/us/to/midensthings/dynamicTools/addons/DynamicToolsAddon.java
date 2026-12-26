package us.to.midensthings.dynamicTools.addons;

import us.to.midensthings.dynamicTools.DynamicTools;

/***
 * The main class of a DynamicTools addon. Addons are jars in plugins/DynamicTools/addons with an addon.yml at the root:
 * <pre>
 * name: MyAddon
 * main: com.example.MyAddon          # the class implementing DynamicToolsAddon, needs a no-argument constructor
 * version: 1.0
 * depend: [ProjectKorra]             # (optional) plugins the addon needs, it isn't loaded if one is missing
 * softdepend: [WorldGuard]           # (optional) plugins the addon can use if they're installed
 * addon-depend: [DTArmorAddon]       # (optional) other addons the addon needs, which load first
 * addon-softdepend: [DTBowAddon]     # (optional) other addons the addon can use if they're installed, which load first
 * </pre>
 * Addons can use the classes of DynamicTools, the Paper API, the plugins listed in depend and softdepend, and the
 * addons listed in addon-depend and addon-softdepend, without DynamicTools depending on those plugins.
 * <p>
 * DynamicTools supports Folia, where the Bukkit scheduler doesn't work. Addons should schedule tasks with
 * us.to.midensthings.dynamicTools.util.Schedulers (or Paper's entity, global region and async schedulers) instead.
 */
public interface DynamicToolsAddon {

    /***
     * Called while DynamicTools is enabling, before materials.yml is loaded and the textures are generated. Register here:
     * <ul>
     *     <li>modifiers, with plugin.getModifierRegistry().registerModifier, so materials can use them</li>
     *     <li>stats, with plugin.getStatRegistry().register (see Stat)</li>
     *     <li>part types, with plugin.getPartTypeRegistry().register (see PartType)</li>
     *     <li>tool types made from them, with plugin.getToolTypeRegistry().register (see ToolType)</li>
     *     <li>workstations that only accept some parts or materials, with plugin.getWorkstationRegistry().register (see Workstation)</li>
     *     <li>materials to add to materials.yml, with plugin.addDefaultMaterials</li>
     *     <li>vanilla items that can't be crafted, with plugin.getVanillaItemBlocker().block</li>
     * </ul>
     * Stats, part types and tool types can only be registered here. Bukkit listeners can be registered with DynamicTools
     * as their plugin. Other plugins may not be enabled yet, but their classes can be used.
     * The addon's own config files go in plugin.getAddonLoader().getDataFolder(this), see AddonLoader.loadConfig.
     */
    void onLoad(DynamicTools plugin);

    /***
     * Called by /dt reload, after DynamicTools has reloaded config.yml and materials.yml. Reload the addon's own
     * config files here.
     */
    default void onReload() {
    }

    /***
     * Called when DynamicTools is disabled.
     */
    default void onDisable() {
    }
}
