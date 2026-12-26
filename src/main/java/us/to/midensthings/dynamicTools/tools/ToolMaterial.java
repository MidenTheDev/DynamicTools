package us.to.midensthings.dynamicTools.tools;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.compat.CraftEngineCompat;
import us.to.midensthings.dynamicTools.compat.ItemsAdderCompat;
import us.to.midensthings.dynamicTools.modifiers.Modifier;
import us.to.midensthings.dynamicTools.parts.PartType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ToolMaterial {
    private static final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);

    private final String id;

    // The material's values and multipliers for every stat, by stat index
    private final double[] statValues;
    private final double[] statMultipliers;

    private final int miningLevel;

    private final String displayName;

    private final List<PartType> validParts;
    private final List<String> validInputMaterials;
    private final List<Tag<Material>> inputTags = new ArrayList<>();
    private final Set<Material> inputItems = new HashSet<>();
    private final Set<String> inputCustomItems = new HashSet<>();

    // Data from custom-attributes, added to the persistent data container of tools made with this material
    private final List<CustomItemData> customData;

    // Multiplies how many of this material the Part Crafter uses for each part
    private final double materialCostRatio;

    // This material's values for the attributes in custom-attributes.yml, by attribute ID
    private final Map<String, CustomAttribute.MaterialValue> customAttributes;

    // The modifiers this material gives tools and their levels
    private final Map<Modifier,Integer> modifiers;

    // The colors used for this material's part textures, null if it has none
    private final MaterialColors colors;

    /***
     * @param statValues the material's value for every registered stat, by its position in Stat.values()
     * @param statMultipliers the material's multiplier for every registered stat, by its position in Stat.values()
     */
    public ToolMaterial(String id, String displayName, int miningLevel, double[] statValues, double[] statMultipliers,
                        List<PartType> validParts, List<String> validInputMaterials, Map<Modifier,Integer> modifiers,
                        MaterialColors colors, List<CustomItemData> customData, double materialCostRatio,
                        Map<String, CustomAttribute.MaterialValue> customAttributes) {
        if (statValues.length != Stat.values().size() || statMultipliers.length != Stat.values().size()) {
            throw new IllegalArgumentException("Material " + id + " needs a value and multiplier for each of the " + Stat.values().size() + " stats");
        }
        this.id = id;
        this.displayName = displayName;
        this.miningLevel = miningLevel;
        this.statValues = statValues.clone();
        this.statMultipliers = statMultipliers.clone();
        this.validParts = validParts;
        this.validInputMaterials = validInputMaterials;
        this.modifiers = modifiers;
        this.colors = colors;
        this.customData = customData;
        this.materialCostRatio = materialCostRatio;
        this.customAttributes = customAttributes;
        parseInputMaterials();
    }

    /***
     * Sorts the entries of the materials list into item tags ("#minecraft:planks"), vanilla items ("minecraft:iron_ingot")
     * and custom items from ItemsAdder or CraftEngine ("my_items:ruby").
     */
    private void parseInputMaterials() {
        for (String entry : validInputMaterials) {
            String normalized = entry.toLowerCase(Locale.ROOT);
            if (normalized.startsWith("#")) {
                NamespacedKey key = NamespacedKey.fromString(normalized.substring(1));
                Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
                if (tag == null) {
                    plugin.getLogger().warning("Unknown item tag " + entry + " in material " + id);
                    continue;
                }
                inputTags.add(tag);
                continue;
            }

            NamespacedKey key = NamespacedKey.fromString(normalized);
            if (key == null) {
                plugin.getLogger().warning("Invalid input material " + entry + " in material " + id);
                continue;
            }
            if (key.getNamespace().equals(NamespacedKey.MINECRAFT)) {
                Material material = Material.matchMaterial(normalized);
                if (material == null || !material.isItem()) {
                    plugin.getLogger().warning("Unknown item " + entry + " in material " + id);
                    continue;
                }
                inputItems.add(material);
            } else {
                inputCustomItems.add(key.asString());
            }
        }
    }

    /***
     * Checks if an item can be used to craft parts of this material.
     * Custom items only match their own ID, so a custom item built on a vanilla item won't match that item's tags.
     */
    public boolean matches(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return false;
        }

        String customId = getCustomItemId(item);
        if (customId != null) {
            return inputCustomItems.contains(customId);
        }

        Material type = item.getType();
        if (inputItems.contains(type)) {
            return true;
        }
        for (Tag<Material> tag : inputTags) {
            if (tag.isTagged(type)) {
                return true;
            }
        }
        return false;
    }

    private static String getCustomItemId(ItemStack item) {
        List<String> compats = plugin.getEnabledCompats();
        if (compats.contains("ItemsAdder")) {
            String id = ItemsAdderCompat.getCustomItemId(item);
            if (id != null) {
                return id;
            }
        }
        if (compats.contains("CraftEngine")) {
            return CraftEngineCompat.getCustomItemId(item);
        }
        return null;
    }

    /***
     * Gets a tool material from the material's ID.
     * @param id
     * @return the ToolMaterial or null if no material is found
     */
    public static ToolMaterial fromId(String id) {
        return plugin.getToolMaterialRegistry().getToolMaterial(id);
    }

    /***
     * Gets the tool material an item can be crafted into.
     * @param item
     * @return the ToolMaterial or null if the item isn't an input for any material
     */
    public static ToolMaterial fromItemStack(ItemStack item) {
        return plugin.getToolMaterialRegistry().getToolMaterial(item);
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    /***
     * @return the material's value for a stat, from materials.yml or the stat's default
     */
    public double getStat(Stat stat) {
        return statValues[stat.getIndex()];
    }

    /***
     * @return the material's multiplier for a stat, from materials.yml or the stat's default
     */
    public double getStatMultiplier(Stat stat) {
        return statMultipliers[stat.getIndex()];
    }

    public double getDurability() {
        return getStat(Stat.DURABILITY);
    }

    public double getDurabilityMultiplier() {
        return getStatMultiplier(Stat.DURABILITY);
    }

    public double getAttackDamage() {
        return getStat(Stat.ATTACK_DAMAGE);
    }

    public double getAttackDamageMultiplier() {
        return getStatMultiplier(Stat.ATTACK_DAMAGE);
    }

    public double getDigSpeed() {
        return getStat(Stat.MINING_SPEED);
    }

    public double getDigSpeedMultiplier() {
        return getStatMultiplier(Stat.MINING_SPEED);
    }

    public int getMiningLevel() {
        return miningLevel;
    }

    public double getAttackSpeed() {
        return getStat(Stat.ATTACK_SPEED);
    }

    public double getAttackSpeedMultiplier() {
        return getStatMultiplier(Stat.ATTACK_SPEED);
    }

    public List<PartType> getValidParts() {
        return validParts;
    }

    public List<String> getValidInputMaterials() {
        return validInputMaterials;
    }

    /***
     * @return the modifiers tools made with this material can get and their levels. Empty if the material has none.
     */
    public Map<Modifier, Integer> getModifiers() {
        return modifiers;
    }

    /***
     * @return the colors for this material's part textures, or null if the material has no textures.
     */
    public MaterialColors getColors() {
        return colors;
    }

    /***
     * @return the data from custom-attributes in materials.yml, added to tools made with this material
     */
    public List<CustomItemData> getCustomData() {
        return customData;
    }

    /***
     * @return this material's values for the attributes in custom-attributes.yml, by attribute ID
     */
    public Map<String, CustomAttribute.MaterialValue> getCustomAttributes() {
        return customAttributes;
    }

    public double getMaterialCostRatio() {
        return materialCostRatio;
    }

    /***
     * @return how many of this material the Part Crafter uses to make the part: the part's standard cost times the
     * material-cost-ratio, rounded down, and at least 1
     */
    public int getMaterialCost(PartType partType) {
        return Math.max(1, (int) Math.floor(partType.getMaterialCost() * materialCostRatio));
    }
}
