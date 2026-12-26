package us.to.midensthings.dynamicTools.tools;

import io.papermc.paper.persistence.PersistentDataContainerView;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import us.to.midensthings.dynamicTools.DynamicTools;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/***
 * A number every material has, which tools work out from their three materials, like attack damage or durability.
 * Each material has a value and a multiplier for it in materials.yml, under stats.&lt;key&gt; and multipliers.&lt;key&gt;.
 * A tool gets: tool type multiplier X (head value + 1/2 handle value + 1/2 binding value) X (mean multiplier of the three).
 * <p>
 * The built-in stats are the constants in this class. Addons can add their own in onLoad, and give them to their tool
 * types with ToolType.Builder.stat:
 * <pre>
 * Stat armor = Stat.builder("armor")
 *         .displayName("Armor")
 *         .attribute(Attribute.ARMOR, toolType -&gt; NamespacedKey.minecraft("armor." + toolType.getId()), 0)
 *         .display(Stat.Display.BONUS)
 *         .materialDefault("iron", 2)
 *         .build();
 * plugin.getStatRegistry().register(armor);
 * </pre>
 * A stat can do any of these with its final value: become a vanilla attribute (attribute), be shown in the tool's lore
 * (display), and be stored on the item for addons to read back with get(ItemStack) (stored). Durability and mining
 * speed are applied by DynamicTools itself.
 */
public final class Stat {

    public static final Stat DURABILITY = builder("durability")
            .displayName("Durability")
            .defaultValue(100)
            .display(Display.HIDDEN)
            .build();
    public static final Stat ATTACK_DAMAGE = builder("attack_damage")
            .displayName("Attack Damage")
            .configKey("attackDamage")
            .defaultValue(1.0)
            // Players have 1 attack damage and 4 attack speed of their own, which vanilla tools subtract the same way
            .attribute(Attribute.ATTACK_DAMAGE, toolType -> NamespacedKey.minecraft("base_attack_damage"), 1.0)
            .build();
    public static final Stat ATTACK_SPEED = builder("attack_speed")
            .displayName("Attack Speed")
            .configKey("attackSpeed")
            .defaultValue(0.8)
            .attribute(Attribute.ATTACK_SPEED, toolType -> NamespacedKey.minecraft("base_attack_speed"), 4.0)
            .build();
    /***
     * How fast mining tools dig. Tool types get it with ToolType.Builder.miningTool(true).
     */
    public static final Stat MINING_SPEED = builder("mining_speed")
            .displayName("Mining Speed")
            .configKey("digSpeed")
            .defaultValue(2)
            .build();

    /***
     * The built-in stats, in the order their lore lines are shown
     */
    public static final List<Stat> BUILT_IN = List.of(DURABILITY, ATTACK_DAMAGE, ATTACK_SPEED, MINING_SPEED);

    /***
     * How a stat is shown in a tool's lore, below the "When in Main Hand:" line.
     */
    public enum Display {
        /***
         * A dark green line like vanilla's base attack damage, e.g. " 4 Attack Damage". Always shown.
         */
        BASE,
        /***
         * A blue line like vanilla's armor, e.g. " +3 Armor", or a red one for a negative value. Always shown,
         * unless the stat is hideWhenZero.
         */
        BONUS,
        /***
         * Not shown, e.g. durability, which the durability bar already shows
         */
        HIDDEN
    }

    private final String id;
    private final String displayName;
    private final String configKey;
    private final String multiplierKey;
    private final double defaultValue;
    private final double defaultMultiplier;
    private final Map<String, Double> materialDefaults;
    private final Display display;
    private final boolean hideWhenZero;
    private final Attribute attribute;
    private final Function<ToolType, NamespacedKey> attributeKey;
    private final double attributeBase;
    private final NamespacedKey storageKey;
    // Set when the stat is registered, the stat's position in every material's and tool's stat arrays
    private int index = -1;

    private Stat(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName != null ? builder.displayName : ToolType.defaultDisplayName(builder.id);
        this.configKey = builder.configKey != null ? builder.configKey : builder.id;
        this.multiplierKey = builder.multiplierKey != null ? builder.multiplierKey : this.configKey;
        this.defaultValue = builder.defaultValue;
        this.defaultMultiplier = builder.defaultMultiplier;
        this.materialDefaults = Map.copyOf(builder.materialDefaults);
        this.display = builder.display != null ? builder.display : (builder.attribute != null ? Display.BASE : Display.HIDDEN);
        this.hideWhenZero = builder.hideWhenZero;
        this.attribute = builder.attribute;
        this.attributeKey = builder.attributeKey;
        this.attributeBase = builder.attributeBase;
        this.storageKey = builder.storageKey;
    }

    /***
     * Starts a new stat. Register it with plugin.getStatRegistry().register in an addon's onLoad.
     * @param id the stat's unique ID. Only lowercase letters, numbers and _.
     */
    public static Builder builder(String id) {
        return new Builder(id);
    }

    /***
     * @return the stat with this ID (any case), or null if there isn't one
     */
    public static Stat fromId(String id) {
        return DynamicTools.getPlugin(DynamicTools.class).getStatRegistry().get(id);
    }

    /***
     * @return every registered stat, the built-in ones first
     */
    public static List<Stat> values() {
        return DynamicTools.getPlugin(DynamicTools.class).getStatRegistry().getStats();
    }

    public String getId() {
        return id;
    }

    /***
     * @return the stat's name in the lore and the Tool Inspector, e.g. "Attack Damage"
     */
    public String getDisplayName() {
        return displayName;
    }

    /***
     * @return the key of the material's value in materials.yml, under stats, e.g. "attackDamage"
     */
    public String getConfigKey() {
        return configKey;
    }

    /***
     * @return the key of the material's multiplier in materials.yml, under multipliers. Usually the same as getConfigKey.
     */
    public String getMultiplierKey() {
        return multiplierKey;
    }

    /***
     * @return the value of a material that doesn't set one in materials.yml, from materialDefault or the stat's default value
     */
    public double getDefaultValue(String materialId) {
        return materialDefaults.getOrDefault(materialId.toLowerCase(Locale.ROOT), defaultValue);
    }

    public double getDefaultMultiplier() {
        return defaultMultiplier;
    }

    public Display getDisplay() {
        return display;
    }

    /***
     * @return true if the stat's lore line and attribute are left out when its value is 0, like armor toughness
     */
    public boolean isHiddenWhenZero() {
        return hideWhenZero;
    }

    /***
     * @return the vanilla attribute the stat's value goes into, or null if it isn't one
     */
    public Attribute getAttribute() {
        return attribute;
    }

    /***
     * @return the key of the stat's attribute modifier on tools of this type
     */
    public NamespacedKey getAttributeKey(ToolType toolType) {
        return attributeKey.apply(toolType);
    }

    /***
     * @return the amount subtracted from the stat's value for its attribute modifier, e.g. the player's own 1 attack damage
     */
    public double getAttributeBase() {
        return attributeBase;
    }

    /***
     * @return the key the final value is stored under on tools, or null if it isn't stored
     */
    public NamespacedKey getStorageKey() {
        return storageKey;
    }

    /***
     * Reads the stat's final value stored on a tool. Only works for stored stats (Builder.stored), and is much faster
     * than rebuilding the tool, e.g. for reading a bow's stats every time it's shot.
     * @return the value, or 0 if the item doesn't have it
     */
    public double get(ItemStack item) {
        if (storageKey == null || item == null || item.isEmpty()) {
            return 0;
        }
        PersistentDataContainerView pdc = item.getPersistentDataContainer();
        return pdc.getOrDefault(storageKey, PersistentDataType.DOUBLE, 0.0);
    }

    /***
     * @return true if the tool has a stored value for this stat
     */
    public boolean has(ItemStack item) {
        return storageKey != null && item != null && !item.isEmpty() && item.getPersistentDataContainer().has(storageKey, PersistentDataType.DOUBLE);
    }

    /***
     * @return the stat's name as a lore component: the attribute's translated name if it has one, otherwise the display name
     */
    public Component getLoreName() {
        return attribute != null ? Component.translatable(attribute) : Component.text(displayName);
    }

    /***
     * @return true if this is one of DynamicTools' own stats
     */
    public boolean isBuiltIn() {
        return BUILT_IN.contains(this);
    }

    int getIndex() {
        return index;
    }

    void setIndex(int index) {
        // The built-in stats get the same index every time the registry is made
        if (this.index != -1 && this.index != index) {
            throw new IllegalStateException("Stat " + id + " is already registered");
        }
        this.index = index;
    }

    @Override
    public String toString() {
        return id;
    }

    public static final class Builder {
        private final String id;
        private String displayName;
        private String configKey;
        private String multiplierKey;
        private double defaultValue;
        private double defaultMultiplier = 1.0;
        private final Map<String, Double> materialDefaults = new HashMap<>();
        private Display display;
        private boolean hideWhenZero;
        private Attribute attribute;
        private Function<ToolType, NamespacedKey> attributeKey;
        private double attributeBase;
        private NamespacedKey storageKey;

        private Builder(String id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        /***
         * @param displayName the name in the lore (for stats without an attribute) and the Tool Inspector.
         *                    Defaults to the ID with each word capitalized.
         */
        public Builder displayName(String displayName) {
            this.displayName = displayName;
            return this;
        }

        /***
         * @param configKey the key in materials.yml under stats and multipliers, e.g. "armorToughness". Defaults to the ID.
         */
        public Builder configKey(String configKey) {
            this.configKey = configKey;
            return this;
        }

        /***
         * @param multiplierKey the key of the multiplier in materials.yml under multipliers, if it's not the same as the
         *                      config key. e.g. "durability" to share the durability multiplier. Defaults to the config key.
         */
        public Builder multiplierKey(String multiplierKey) {
            this.multiplierKey = multiplierKey;
            return this;
        }

        /***
         * @param defaultValue the value of materials that don't set one and have no materialDefault. Defaults to 0.
         */
        public Builder defaultValue(double defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /***
         * @param defaultMultiplier the multiplier of materials that don't set one. Defaults to 1.
         */
        public Builder defaultMultiplier(double defaultMultiplier) {
            this.defaultMultiplier = defaultMultiplier;
            return this;
        }

        /***
         * Sets the value of one material for when materials.yml doesn't set it, so the stat works with the default
         * materials without editing materials.yml.
         * @param materialId the material's ID in materials.yml, e.g. "iron"
         */
        public Builder materialDefault(String materialId, double value) {
            materialDefaults.put(materialId.toLowerCase(Locale.ROOT), value);
            return this;
        }

        /***
         * Sets the values of several materials for when materials.yml doesn't set them, see materialDefault.
         */
        public Builder materialDefaults(Map<String, Double> values) {
            values.forEach(this::materialDefault);
            return this;
        }

        /***
         * @param display how the stat is shown in the lore. Defaults to BASE for stats with an attribute, otherwise HIDDEN.
         */
        public Builder display(Display display) {
            this.display = Objects.requireNonNull(display, "display");
            return this;
        }

        /***
         * Leaves out the stat's lore line and attribute modifier when its value is 0, like armor toughness on iron armor.
         */
        public Builder hideWhenZero() {
            this.hideWhenZero = true;
            return this;
        }

        /***
         * Makes the stat's value a vanilla attribute modifier on tools, in the tool type's attribute slot.
         * @param attribute the attribute, e.g. Attribute.ARMOR
         * @param key the key of the modifier on each tool type. Keys have to be different for tool types worn in
         *            different slots at the same time, or their modifiers replace each other, which is why vanilla uses
         *            armor.helmet, armor.chestplate...
         * @param base subtracted from the value, e.g. 1 for attack damage, as players already have 1 attack damage
         */
        public Builder attribute(Attribute attribute, Function<ToolType, NamespacedKey> key, double base) {
            this.attribute = Objects.requireNonNull(attribute, "attribute");
            this.attributeKey = Objects.requireNonNull(key, "key");
            this.attributeBase = base;
            return this;
        }

        /***
         * Makes the stat's value a vanilla attribute modifier on tools, with the key dynamictools:&lt;id&gt;.&lt;tool type&gt;.
         */
        public Builder attribute(Attribute attribute) {
            return attribute(attribute, toolType -> new NamespacedKey("dynamictools", id + "." + toolType.getId()), 0);
        }

        /***
         * Stores the stat's final value on tools as a DOUBLE under dynamictools:stat/&lt;id&gt;, so it can be read
         * back quickly with get(ItemStack), e.g. in an event.
         */
        public Builder stored() {
            this.storageKey = new NamespacedKey("dynamictools", "stat/" + id);
            return this;
        }

        public Stat build() {
            return new Stat(this);
        }
    }
}
