package us.to.midensthings.dynamicTools.tools;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/***
 * The stats of a tool while it's being built, after the materials have been applied. StatModifiers change these.
 * A tool only has the stats its tool type uses (see ToolType.getStats), so has(stat) is false for the rest.
 */
public class ToolStats {

    /***
     * An attribute other than the tool's stats, e.g. interaction range. Applied in the tool type's attribute slot,
     * e.g. the main hand for tools.
     */
    public record ExtraAttribute(Attribute attribute, double amount, AttributeModifier.Operation operation) {}

    private final ToolType toolType;
    // By stat index, NaN for the stats the tool doesn't have
    private final double[] values;
    private final List<ExtraAttribute> extraAttributes = new ArrayList<>();
    // The tool's values for the attributes in custom-attributes.yml, by attribute ID. Only attributes its materials set.
    private final Map<String, Double> customAttributes = new LinkedHashMap<>();

    /***
     * Starts with none of the stats set.
     */
    public ToolStats(ToolType toolType) {
        this.toolType = toolType;
        this.values = new double[Stat.values().size()];
        Arrays.fill(values, Double.NaN);
    }

    /***
     * @return the tool type whose stats these are
     */
    public ToolType getToolType() {
        return toolType;
    }

    /***
     * @return true if the tool has this stat
     */
    public boolean has(Stat stat) {
        return !Double.isNaN(values[stat.getIndex()]);
    }

    /***
     * @return the tool's value for the stat, or 0 if it doesn't have it
     */
    public double get(Stat stat) {
        double value = values[stat.getIndex()];
        return Double.isNaN(value) ? 0 : value;
    }

    /***
     * Sets the tool's value for a stat. Setting a stat the tool type doesn't use does nothing, so a modifier can change
     * a stat without checking which tools have it.
     */
    public void set(Stat stat, double value) {
        if (has(stat)) {
            values[stat.getIndex()] = value;
        }
    }

    /***
     * Multiplies the tool's value for a stat, e.g. multiply(Stat.ATTACK_SPEED, 1.1) for 10% more. Does nothing if the tool doesn't have it.
     */
    public void multiply(Stat stat, double factor) {
        set(stat, get(stat) * factor);
    }

    /***
     * Adds to the tool's value for a stat. Does nothing if the tool doesn't have it.
     */
    public void add(Stat stat, double amount) {
        set(stat, get(stat) + amount);
    }

    /***
     * Gives the tool a stat. Only used while building the tool, from its tool type's stats.
     */
    void init(Stat stat, double value) {
        values[stat.getIndex()] = value;
    }

    /***
     * Adds an attribute modifier to the tool for anything that isn't one of its stats.
     * e.g. addAttribute(Attribute.ENTITY_INTERACTION_RANGE, 0.5, AttributeModifier.Operation.ADD_NUMBER)
     */
    public void addAttribute(Attribute attribute, double amount, AttributeModifier.Operation operation) {
        extraAttributes.add(new ExtraAttribute(attribute, amount, operation));
    }

    public List<ExtraAttribute> getExtraAttributes() {
        return extraAttributes;
    }

    public double getAttackDamage() {
        return get(Stat.ATTACK_DAMAGE);
    }

    public void setAttackDamage(double attackDamage) {
        set(Stat.ATTACK_DAMAGE, attackDamage);
    }

    public double getAttackSpeed() {
        return get(Stat.ATTACK_SPEED);
    }

    public void setAttackSpeed(double attackSpeed) {
        set(Stat.ATTACK_SPEED, attackSpeed);
    }

    /***
     * @return the tool's durability, from its tool type's durability stat (e.g. armor durability for armor)
     */
    public double getDurability() {
        return get(toolType.getDurabilityStat());
    }

    /***
     * Sets the tool's durability, through its tool type's durability stat (e.g. armor durability for armor)
     */
    public void setDurability(double durability) {
        set(toolType.getDurabilityStat(), durability);
    }

    public double getDigSpeed() {
        return get(Stat.MINING_SPEED);
    }

    public void setDigSpeed(double digSpeed) {
        set(Stat.MINING_SPEED, digSpeed);
    }

    /***
     * @return the tool's value for a custom attribute from custom-attributes.yml, or null if the tool doesn't have it
     */
    public Double getCustomAttribute(String id) {
        return customAttributes.get(id);
    }

    /***
     * Sets the tool's value for a custom attribute from custom-attributes.yml, adding it if the tool doesn't have it yet.
     */
    public void setCustomAttribute(String id, double value) {
        customAttributes.put(id, value);
    }

    public Map<String, Double> getCustomAttributes() {
        return customAttributes;
    }
}
