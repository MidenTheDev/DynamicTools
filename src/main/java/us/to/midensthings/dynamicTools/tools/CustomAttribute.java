package us.to.midensthings.dynamicTools.tools;

import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.compat.ReliqueCompat;
import us.to.midensthings.dynamicTools.util.NamespacedKeys;
import us.to.midensthings.dynamicTools.util.TypeSets;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/***
 * A custom stat from custom-attributes.yml, e.g. for other plugins to read. Materials give it a value and multiplier,
 * which are weighted onto tools like attack damage, and the result is stored in the tool's persistent data container
 * as a DOUBLE under namespace:id.
 * @param id the attribute's ID, also the key in materials.yml
 * @param key where the final value is stored on tools
 * @param displayOnTools show the value in the tool's lore
 * @param displayName the lore line (MiniMessage), with %final_value% replaced by the value
 * @param defaultValue the value for materials that don't set one
 * @param defaultMultiplier the multiplier for materials that don't set one
 * @param validToolTypes the tool types that get this attribute, all of them if valid-tool-types isn't set
 */
public record CustomAttribute(String id, NamespacedKey key, boolean displayOnTools, String displayName,
                              double defaultValue, double defaultMultiplier, Set<ToolType> validToolTypes) {
    private static final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);
    // Doubles first, since that's what DynamicTools writes
    private static final List<PersistentDataType<?, ? extends Number>> NUMBER_TYPES = List.of(PersistentDataType.DOUBLE,
            PersistentDataType.FLOAT, PersistentDataType.LONG, PersistentDataType.INTEGER, PersistentDataType.SHORT, PersistentDataType.BYTE);

    /***
     * A material's value and multiplier for an attribute.
     */
    public record MaterialValue(double value, double multiplier) {}

    /***
     * Reads every attribute from custom-attributes.yml. Invalid ones are skipped with a warning.
     */
    public static Map<String, CustomAttribute> loadAll(ConfigurationSection config) {
        Map<String, CustomAttribute> attributes = new LinkedHashMap<>();
        for (String id : config.getKeys(false)) {
            String namespace = config.getString(id + ".namespace", "dynamictools").toLowerCase(Locale.ROOT);
            NamespacedKey key = NamespacedKey.fromString(namespace + ":" + id);
            if (key == null) {
                plugin.getLogger().warning("Invalid custom attribute " + id + " (namespace " + namespace + ") in custom-attributes.yml."
                        + " IDs and namespaces can only use lowercase letters, numbers, _ - . and /");
                continue;
            }
            attributes.put(id, new CustomAttribute(
                    id,
                    key,
                    config.getBoolean(id + ".display-on-tools", false),
                    config.getString(id + ".display-name", "%final_value% " + id),
                    config.getDouble(id + ".default-value", 0.0),
                    config.getDouble(id + ".default-multiplier", 1.0),
                    loadToolTypes(config.getStringList(id + ".valid-tool-types"), id)));
        }
        return attributes;
    }

    /***
     * @return the tool types from valid-tool-types, or every tool type if the list is empty or missing.
     * Unknown tool types are skipped with a warning, or a debug message for armor from before it moved to DTArmorAddon.
     */
    private static Set<ToolType> loadToolTypes(List<String> names, String id) {
        if (names.isEmpty()) {
            // Includes tool types added by addons
            return TypeSets.all;
        }
        Set<ToolType> toolTypes = new HashSet<>();
        List<String> unknown = new ArrayList<>();
        List<String> legacyArmor = new ArrayList<>();
        for (String name : names) {
            ToolType toolType = ToolType.fromId(name);
            if (toolType != null) {
                toolTypes.add(toolType);
            } else if (DynamicTools.ARMOR_TOOL_IDS.contains(name.toLowerCase(Locale.ROOT))) {
                legacyArmor.add(name);
            } else {
                unknown.add(name);
            }
        }
        if (!legacyArmor.isEmpty()) {
            plugin.debug("Ignoring " + String.join(", ", legacyArmor) + " in valid-tool-types of custom attribute " + id
                    + ", as DTArmorAddon isn't installed");
        }
        if (!unknown.isEmpty()) {
            plugin.getLogger().warning("Unknown tool types " + String.join(", ", unknown) + " in valid-tool-types of custom attribute " + id
                    + ". Use any of " + ToolType.values());
        }
        if (toolTypes.isEmpty()) {
            if (unknown.isEmpty()) {
                plugin.debug("Custom attribute " + id + " only goes on armor, so no tools will get it until DTArmorAddon is installed");
            } else {
                plugin.getLogger().warning("Custom attribute " + id + " has no valid tool types, so no tools will get it");
            }
        }
        return toolTypes;
    }

    /***
     * @return true if tools of this type get the attribute
     */
    public boolean appliesTo(ToolType toolType) {
        return validToolTypes.contains(toolType);
    }

    /***
     * Gets the total value of this attribute for an entity: the tools it holds in its main hand, the armor it's
     * wearing, its equipped relics if Relique is installed, and the amount plugins have added to the entity itself
     * with {@link #addValue(LivingEntity, double)}. Like vanilla attributes, a tool only counts in the slot it gives
     * its stats in, so a helmet held in the main hand or a sword in an armor slot doesn't add anything. Any relic with
     * the attribute counts, whether or not it's a DynamicTools item.
     * On Folia, call this on the entity's thread.
     * @param entity a player or any other entity that can hold and wear items
     * @return the sum of the attribute's values, or 0 if nothing gives it
     */
    public double getValue(LivingEntity entity) {
        double total = getEntityValue(entity);
        EntityEquipment equipment = entity.getEquipment();
        if (equipment != null) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (!entity.canUseEquipmentSlot(slot)) {
                    continue;
                }
                ItemStack item = equipment.getItem(slot);
                ToolType toolType = getToolType(item);
                if (toolType != null && toolType.getAttributeSlot().test(slot)) {
                    total += getValue(item);
                }
            }
        }
        if (plugin.isReliqueEnabled()) {
            for (ItemStack relic : ReliqueCompat.getEquippedRelics(entity)) {
                total += getValue(relic);
            }
        }
        return total;
    }

    /***
     * Adds to the amount of this attribute an entity has on its own, on top of what its items give. It's stored in the
     * entity's persistent data container under the attribute's key, so it stays after logging out and restarts.
     * The amount is shared by every plugin, so there's no way to set it: add an amount, and remove the same amount
     * with {@link #removeValue(LivingEntity, double)} when it should end, so other plugins' amounts stay.
     * On Folia, call this on the entity's thread.
     * @param amount the amount to add, which can be negative to lower the attribute
     */
    public void addValue(LivingEntity entity, double amount) {
        if (amount == 0 || !Double.isFinite(amount)) {
            return;
        }
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        double total = getEntityValue(entity) + amount;
        // Removed once everything that was added is removed again, ignoring floating point leftovers
        if (Math.abs(total) < 1.0E-9) {
            pdc.remove(key);
        } else {
            pdc.set(key, PersistentDataType.DOUBLE, total);
        }
    }

    /***
     * Removes an amount added with {@link #addValue(LivingEntity, double)}.
     * On Folia, call this on the entity's thread.
     * @param amount the amount to remove
     */
    public void removeValue(LivingEntity entity, double amount) {
        addValue(entity, -amount);
    }

    /***
     * @return the amount of this attribute plugins have added to the entity itself, not counting its items
     */
    public double getEntityValue(LivingEntity entity) {
        return readNumber(entity.getPersistentDataContainer());
    }

    /***
     * Adds to the amount of a custom attribute an entity has on its own. See {@link #addValue(LivingEntity, double)}.
     * @param id the attribute's ID in custom-attributes.yml
     * @return false if there's no attribute with that ID
     */
    public static boolean addValue(LivingEntity entity, String id, double amount) {
        CustomAttribute attribute = plugin.getCustomAttributes().get(id);
        if (attribute == null) {
            return false;
        }
        attribute.addValue(entity, amount);
        return true;
    }

    /***
     * Removes an amount added with {@link #addValue(LivingEntity, String, double)}.
     * @param id the attribute's ID in custom-attributes.yml
     * @return false if there's no attribute with that ID
     */
    public static boolean removeValue(LivingEntity entity, String id, double amount) {
        return addValue(entity, id, -amount);
    }

    /***
     * @return the value of this attribute stored on the item, or 0 if it doesn't have one
     */
    public double getValue(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return 0;
        }
        return readNumber(item.getPersistentDataContainer());
    }

    /***
     * Reads this attribute's value from a data container. Values are written as doubles, but items made another way
     * (other plugins, commands, older versions) may hold any number type, which reading as a double would throw on.
     * @return the value as a double, or 0 if there isn't a number stored under the attribute's key
     */
    private double readNumber(PersistentDataContainerView pdc) {
        if (!pdc.has(key)) {
            return 0;
        }
        for (PersistentDataType<?, ? extends Number> type : NUMBER_TYPES) {
            if (pdc.has(key, type)) {
                Number value = pdc.get(key, type);
                return value == null ? 0 : value.doubleValue();
            }
        }
        return 0;
    }

    /***
     * Gets the total value of a custom attribute across the tools an entity holds in its main hand and the armor it's
     * wearing. See {@link #getValue(LivingEntity)}.
     * @param id the attribute's ID in custom-attributes.yml
     * @return the sum of the attribute's values, or 0 if none of the items have it or there's no attribute with that ID
     */
    public static double getValue(LivingEntity entity, String id) {
        CustomAttribute attribute = plugin.getCustomAttributes().get(id);
        return attribute == null ? 0 : attribute.getValue(entity);
    }

    /***
     * @return the tool type of a DynamicTools tool, or null if the item isn't one
     */
    private static ToolType getToolType(ItemStack item) {
        if (!ToolItems.isTool(item)) {
            return null;
        }
        String name = item.getPersistentDataContainer().get(NamespacedKeys.toolType, PersistentDataType.STRING);
        return ToolType.fromId(name);
    }

    /***
     * Reads a material's custom-attributes section. Attributes that aren't in custom-attributes.yml are skipped with a warning,
     * and a missing value or multiplier uses the attribute's default.
     */
    public static Map<String, MaterialValue> loadMaterialValues(ConfigurationSection section, Map<String, CustomAttribute> attributes, String material) {
        Map<String, MaterialValue> values = new LinkedHashMap<>();
        if (section == null) {
            return values;
        }
        for (String id : section.getKeys(false)) {
            CustomAttribute attribute = attributes.get(id);
            if (attribute == null) {
                plugin.getLogger().warning("Unknown custom attribute " + id + " in material " + material + ". Add it to custom-attributes.yml first.");
                continue;
            }
            values.put(id, new MaterialValue(
                    section.getDouble(id + ".value", attribute.defaultValue()),
                    section.getDouble(id + ".multiplier", attribute.defaultMultiplier())));
        }
        return values;
    }

    /***
     * Weights the attribute onto a tool the same way as attack damage:
     * (Head value + 1/2 handle value + 1/2 binding value) X (Mean multiplier across all parts).
     * Materials that don't set the attribute use its default value and multiplier.
     * @return the tool's value, or null if none of the materials set the attribute
     */
    public Double calculate(ToolMaterial primary, ToolMaterial secondary, ToolMaterial tertiary) {
        MaterialValue p = primary.getCustomAttributes().get(id);
        MaterialValue s = secondary.getCustomAttributes().get(id);
        MaterialValue t = tertiary.getCustomAttributes().get(id);
        if (p == null && s == null && t == null) {
            return null;
        }
        MaterialValue fallback = new MaterialValue(defaultValue, defaultMultiplier);
        p = p == null ? fallback : p;
        s = s == null ? fallback : s;
        t = t == null ? fallback : t;
        return (p.value() + (0.5 * s.value()) + (0.5 * t.value())) * ((p.multiplier() + s.multiplier() + t.multiplier()) / 3);
    }
}
