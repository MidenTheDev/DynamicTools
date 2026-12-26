package us.to.midensthings.dynamicTools.tools;

import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlotGroup;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.resourcepack.EquipmentModel;
import us.to.midensthings.dynamicTools.resourcepack.ItemModelTemplate;
import us.to.midensthings.dynamicTools.resourcepack.Textures;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/***
 * A kind of tool, weapon or other item and the three parts it's made of. The built-in tool types are the constants in
 * this class. Addons can add their own in their onLoad, after registering any new part types and stats they use:
 * <pre>
 * ToolType hammer = ToolType.builder("hammer")
 *         .displayName("Hammer")
 *         .parts(hammerHead, PartType.HANDLE, PartType.BINDING)
 *         .attackDamageMod(1.1)
 *         .attackSpeedMod(0.5)
 *         .miningTool(true)
 *         .weapon(true)
 *         .baseItem(ToolType.BaseItem.tiered("PICKAXE"))
 *         .textures(Textures.read(MyAddon.class, "textures/hammer/head.png"),
 *                   Textures.read(MyAddon.class, "textures/hammer/handle.png"),
 *                   Textures.read(MyAddon.class, "textures/hammer/binding.png"))
 *         .build();
 * plugin.getToolTypeRegistry().register(hammer);
 * </pre>
 * The primary part counts fully towards the tool's stats, the secondary and tertiary parts count for half.
 * A tool type decides which stats its tools have (attack damage, mining speed, an addon's armor...), which slot their
 * attributes apply in, and how they're drawn.
 */
public final class ToolType {

    /***
     * The tag of tool types that dig blocks. Modifiers for tools (TypeSets.onlyTools) go on these.
     */
    public static final String TAG_MINING = "mining";
    /***
     * The tag of melee weapons. Modifiers for weapons (TypeSets.onlyWeapons) go on these.
     */
    public static final String TAG_WEAPON = "weapon";

    // sword, base damage
    // axe, 25% more damage
    // spear, 33% less damage
    // mace, 25% less damage

    public static final ToolType PICKAXE = builtInTool("pickaxe", 0.25, 0.75, PartType.PICKAXE_HEAD, true, false, BaseItem.tiered("PICKAXE"));
    public static final ToolType AXE = builtInTool("axe", 1.25, 0.625, PartType.AXE_HEAD, true, true, BaseItem.tiered("AXE"));
    public static final ToolType SHOVEL = builtInTool("shovel", 0.25, 0.625, PartType.SHOVEL_HEAD, true, false, BaseItem.tiered("SHOVEL"));
    public static final ToolType HOE = builtInTool("hoe", 0.2, 2.5, PartType.HOE_HEAD, true, false, BaseItem.tiered("HOE"));

    public static final ToolType SWORD = builtInTool("sword", 1.0, 1.0, PartType.SWORD_BLADE, false, true, BaseItem.tiered("SWORD"));
    public static final ToolType MACE = builtInTool("mace", 0.75, 0.375, PartType.MACE_CORE, false, true, BaseItem.fixed(Material.MACE));
    public static final ToolType SPEAR = builtInTool("spear", 0.66, 0.66, PartType.SPEAR_HEAD, false, true, BaseItem.tiered("SPEAR"));

    // Armor is in the official DTArmorAddon

    /***
     * The built-in tool types
     */
    public static final List<ToolType> BUILT_IN = List.of(PICKAXE, AXE, SHOVEL, HOE, SWORD, MACE, SPEAR);

    private final String id;
    private final String displayName;
    private final PartType primaryPart;
    private final PartType secondaryPart;
    private final PartType tertiaryPart;
    private final List<PartType> parts;
    private final List<String> partNames;
    private final Map<Stat, Double> statMultipliers;
    private final Stat durabilityStat;
    // Sorted by stat registration order when the tool type is registered, which is the order of the lore lines
    private List<Stat> stats;
    private final Set<String> tags;
    private final EquipmentSlotGroup attributeSlot;
    private final BaseItem baseItem;

    // How the tool is drawn
    private final Layers layers;
    private final boolean primaryLayerFromPartIcon;
    private final boolean sharedBrightness;
    private final Map<String, Layers> modelStates;
    private final Map<String, BufferedImage> modelStateOverlays;
    private final ItemModelTemplate itemModelTemplate;
    private final String modelPath;
    private final String itemModelParent;
    private final EquipmentModel equipmentModel;

    private ToolType(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName != null ? builder.displayName : defaultDisplayName(builder.id);
        this.primaryPart = builder.primaryPart;
        this.secondaryPart = builder.secondaryPart;
        this.tertiaryPart = builder.tertiaryPart;
        this.parts = List.of(primaryPart, secondaryPart, tertiaryPart);
        this.partNames = List.copyOf(builder.partNames);
        Map<Stat, Double> multipliers = new LinkedHashMap<>(builder.statMultipliers);
        // durability() decides the durability stat's multiplier, otherwise stat(Stat.DURABILITY, x) can
        if (builder.durabilityExplicit) {
            multipliers.put(builder.durabilityStat, builder.durabilityMultiplier);
        } else {
            multipliers.putIfAbsent(builder.durabilityStat, 1.0);
        }
        this.statMultipliers = Collections.unmodifiableMap(multipliers);
        this.durabilityStat = builder.durabilityStat;
        this.stats = List.copyOf(multipliers.keySet());
        this.tags = Collections.unmodifiableSet(new LinkedHashSet<>(builder.tags));
        this.attributeSlot = builder.attributeSlot;
        this.baseItem = builder.baseItem;

        this.primaryLayerFromPartIcon = builder.primaryLayerFromPartIcon;
        this.sharedBrightness = builder.sharedBrightness;
        BufferedImage primary = primaryLayerFromPartIcon ? primaryPart.getTexture() : builder.primaryTexture;
        this.layers = primary != null && builder.secondaryTexture != null && builder.tertiaryTexture != null
                ? new Layers(primary, builder.secondaryTexture, builder.tertiaryTexture)
                : null;
        // Model states without their own texture for a layer use the default layer
        Map<String, Layers> states = new LinkedHashMap<>();
        if (layers != null) {
            builder.modelStates.forEach((name, state) -> states.put(name, new Layers(
                    state.primary() != null && !primaryLayerFromPartIcon ? state.primary() : layers.primary(),
                    state.secondary() != null ? state.secondary() : layers.secondary(),
                    state.tertiary() != null ? state.tertiary() : layers.tertiary())));
        }
        this.modelStates = Collections.unmodifiableMap(states);
        Map<String, BufferedImage> overlays = new LinkedHashMap<>(builder.modelStateOverlays);
        overlays.keySet().retainAll(states.keySet());
        this.modelStateOverlays = Collections.unmodifiableMap(overlays);
        this.itemModelTemplate = builder.itemModelTemplate;
        this.modelPath = builder.modelPath != null ? builder.modelPath : "tool/" + builder.id;
        this.itemModelParent = builder.itemModelParent;
        this.equipmentModel = builder.equipmentModel;
    }

    private static ToolType builtInTool(String id, double attackDamageMod, double attackSpeedMod, PartType head,
                                        boolean miningTool, boolean weapon, BaseItem baseItem) {
        String folder = "textures/item/tool/" + id + "/";
        return builder(id)
                .parts(head, PartType.HANDLE, PartType.BINDING)
                .attackDamageMod(attackDamageMod)
                .attackSpeedMod(attackSpeedMod)
                .miningTool(miningTool)
                .weapon(weapon)
                .baseItem(baseItem)
                .textures(Textures.builtIn(folder + "head.png"), Textures.builtIn(folder + "handle.png"), Textures.builtIn(folder + "binding.png"))
                .build();
    }

    /***
     * Starts a new tool type. Register it with plugin.getToolTypeRegistry().register in an addon's onLoad.
     * @param id the tool type's unique ID, used in the commands and config files. Only lowercase letters, numbers and _.
     */
    public static Builder builder(String id) {
        return new Builder(id);
    }

    /***
     * @return the tool type with this ID (any case, so "PICKAXE" works too), or null if there isn't one
     */
    public static ToolType fromId(String id) {
        return DynamicTools.getPlugin(DynamicTools.class).getToolTypeRegistry().get(id);
    }

    /***
     * @return every registered tool type, the built-in ones first, in the order they were registered
     */
    public static List<ToolType> values() {
        return DynamicTools.getPlugin(DynamicTools.class).getToolTypeRegistry().getToolTypes();
    }

    /***
     * Finds the tool type made from the given parts.
     * @return the ToolType, or null if the parts don't make a tool.
     */
    public static ToolType fromParts(PartType primaryPart, PartType secondaryPart, PartType tertiaryPart) {
        for (ToolType toolType : values()) {
            if (toolType.primaryPart == primaryPart && toolType.secondaryPart == secondaryPart && toolType.tertiaryPart == tertiaryPart) {
                return toolType;
            }
        }
        return null;
    }

    /***
     * @return the tool type's unique ID, e.g. "pickaxe"
     */
    public String getId() {
        return id;
    }

    /***
     * @return the ID in uppercase, e.g. "PICKAXE". This is what's stored on tool items, the same as the enum constant
     * names tool types used to have.
     */
    public String name() {
        return id.toUpperCase(Locale.ROOT);
    }

    /***
     * @return the stats tools of this type have, including the durability stat, in the order of their lore lines
     */
    public List<Stat> getStats() {
        return stats;
    }

    /***
     * @return true if tools of this type have the stat
     */
    public boolean hasStat(Stat stat) {
        return statMultipliers.containsKey(stat);
    }

    /***
     * @return how much this tool type multiplies the stat by, e.g. 1.25 attack damage for an axe, or 0 if it doesn't have the stat
     */
    public double getStatMultiplier(Stat stat) {
        return statMultipliers.getOrDefault(stat, 0.0);
    }

    /***
     * @return the stat that becomes the tool's max durability: Stat.DURABILITY unless the tool type uses another one
     */
    public Stat getDurabilityStat() {
        return durabilityStat;
    }

    /***
     * @return the tool type's tags, e.g. "mining" and "weapon", which modifiers use to pick the tools they go on (see TypeSets)
     */
    public Set<String> getTags() {
        return tags;
    }

    public boolean hasTag(String tag) {
        return tags.contains(tag);
    }

    /***
     * @deprecated armor is in DTArmorAddon now, check for its tag with hasTag("armor") instead
     */
    @Deprecated(since = "1.1.0")
    public boolean isArmor() {
        return hasTag("armor");
    }

    /***
     * @return the slots the tool's attributes apply in, e.g. the main hand for tools
     */
    public EquipmentSlotGroup getAttributeSlot() {
        return attributeSlot;
    }

    /***
     * @deprecated use getStatMultiplier(Stat.ATTACK_DAMAGE)
     */
    @Deprecated(since = "1.1.0")
    public double getAttackDamageMod() {
        return getStatMultiplier(Stat.ATTACK_DAMAGE);
    }

    /***
     * @deprecated use getStatMultiplier(Stat.ATTACK_SPEED)
     */
    @Deprecated(since = "1.1.0")
    public double getAttackSpeedMod() {
        return getStatMultiplier(Stat.ATTACK_SPEED);
    }

    public List<PartType> getParts() {
        return parts;
    }

    public PartType getPrimaryPart() {
        return primaryPart;
    }

    public PartType getSecondaryPart() {
        return secondaryPart;
    }

    public PartType getTertiaryPart() {
        return tertiaryPart;
    }

    /***
     * @return what each part is called on this tool type, e.g. "Head", "Handle" and "Binding"
     */
    public List<String> getPartNames() {
        return partNames;
    }

    /***
     * @param index 0 for the primary part, 1 for the secondary and 2 for the tertiary
     * @return what the part is called on this tool type, e.g. "Head"
     */
    public String getPartName(int index) {
        return partNames.get(index);
    }

    /***
     * @return true if this tool type digs blocks, and so has a mining speed. Modifiers for tools (TypeSets.onlyTools) go on these.
     */
    public boolean isMiningTool() {
        return hasTag(TAG_MINING);
    }

    /***
     * @return true if this tool type is a melee weapon. Modifiers for weapons (TypeSets.onlyWeapons) go on these.
     */
    public boolean isWeapon() {
        return hasTag(TAG_WEAPON);
    }

    /***
     * @return the vanilla item tools of this type are made from at a mining level (1 wood, 2 stone, 3 iron, 4 diamond)
     */
    public Material getBaseItem(int miningLevel) {
        return baseItem.forMiningLevel(miningLevel);
    }

    /***
     * @return the grayscale layers finished tools of this type are drawn with, or null if it has none and keeps its vanilla look
     */
    public Layers getLayers() {
        return layers;
    }

    /***
     * @return true if the primary layer is the primary part's icon, like armor, instead of a texture of its own
     */
    public boolean isPrimaryLayerFromPartIcon() {
        return primaryLayerFromPartIcon;
    }

    /***
     * @return true if the three layers are recolored with one brightness range, so each stays as light or dark compared to the others
     */
    public boolean hasSharedBrightness() {
        return sharedBrightness;
    }

    /***
     * @return the layers of each extra model state (e.g. a bow being pulled), by name, with the default layers filled in
     * where the state doesn't have its own. Empty if the tool type has none or has no layers.
     */
    public Map<String, Layers> getModelStates() {
        return modelStates;
    }

    /***
     * @return the overlay of a model state, drawn on top of its layers without being recolored, or null if it has none
     */
    public BufferedImage getModelStateOverlay(String state) {
        return modelStateOverlays.get(state);
    }

    /***
     * @return what puts the models of the model states together into the tool's item model
     */
    public ItemModelTemplate getItemModelTemplate() {
        return itemModelTemplate;
    }

    /***
     * @return where the tool's generated item model is, under assets/dynamictools/items, e.g. "tool/pickaxe".
     * Its textures and models are in folders of the same name.
     */
    public String getModelPath() {
        return modelPath;
    }

    /***
     * @return the parent of the generated models, which decides how the tool is held, e.g. minecraft:item/handheld
     */
    public String getItemModelParent() {
        return itemModelParent;
    }

    /***
     * @return how the tool is drawn while worn, or null if it isn't worn or keeps its base item's look
     */
    public EquipmentModel getEquipmentModel() {
        return equipmentModel;
    }

    public String getDisplayName() {
        return displayName;
    }

    /***
     * @return true if this is one of DynamicTools' own tool types
     */
    public boolean isBuiltIn() {
        return BUILT_IN.contains(this);
    }

    /***
     * Checks that every stat is registered and sorts them into the order of their lore lines.
     * Called by the registry when the tool type is registered.
     */
    void prepareStats(StatRegistry registry) {
        for (Stat stat : statMultipliers.keySet()) {
            if (registry.get(stat.getId()) != stat) {
                throw new IllegalArgumentException("Tool type " + id + " uses the stat " + stat.getId() + ", which isn't registered. Register it first.");
            }
        }
        List<Stat> sorted = new ArrayList<>(statMultipliers.keySet());
        sorted.sort(Comparator.comparingInt(Stat::getIndex));
        this.stats = List.copyOf(sorted);
    }

    @Override
    public String toString() {
        return id;
    }

    static String defaultDisplayName(String id) {
        StringBuilder displayName = new StringBuilder();
        for (String word : id.split("_")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!displayName.isEmpty()) {
                displayName.append(' ');
            }
            displayName.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return displayName.toString();
    }

    /***
     * The grayscale layers of a finished tool, positioned where each part sits on it, e.g. the head, handle and binding.
     */
    public record Layers(BufferedImage primary, BufferedImage secondary, BufferedImage tertiary) {}

    /***
     * Picks the vanilla item a tool is made from, which sets how it mines (its tool rules), its sounds and its enchantability.
     */
    @FunctionalInterface
    public interface BaseItem {
        /***
         * @param miningLevel the tool's mining level: 1 wood, 2 stone, 3 iron, 4 diamond (lower counts as 1, higher as 4)
         */
        Material forMiningLevel(int miningLevel);

        /***
         * @param name the end of the vanilla items' names, e.g. "PICKAXE" for WOODEN_PICKAXE, STONE_PICKAXE, IRON_PICKAXE and DIAMOND_PICKAXE
         * @return the wooden, stone, iron or diamond item for the mining level
         * @throws IllegalArgumentException if one of the four items doesn't exist
         */
        static BaseItem tiered(String name) {
            return tiers(name, "WOODEN_", "STONE_", "IRON_", "DIAMOND_");
        }

        /***
         * @param name the end of the vanilla armor's names, e.g. "HELMET" for LEATHER_HELMET, CHAINMAIL_HELMET, IRON_HELMET and DIAMOND_HELMET
         * @return the leather, chainmail, iron or diamond armor for the mining level of the primary part's material
         * @throws IllegalArgumentException if one of the four items doesn't exist
         */
        static BaseItem armorTiered(String name) {
            return tiers(name, "LEATHER_", "CHAINMAIL_", "IRON_", "DIAMOND_");
        }

        /***
         * @return the same item at every mining level, e.g. Material.MACE
         */
        static BaseItem fixed(Material material) {
            if (!material.isItem()) {
                throw new IllegalArgumentException(material + " isn't an item");
            }
            return miningLevel -> material;
        }

        private static BaseItem tiers(String name, String... prefixes) {
            Material[] items = new Material[prefixes.length];
            for (int i = 0; i < prefixes.length; i++) {
                items[i] = Material.matchMaterial(prefixes[i] + name.toUpperCase(Locale.ROOT));
                if (items[i] == null || !items[i].isItem()) {
                    throw new IllegalArgumentException("There's no vanilla item called " + prefixes[i] + name.toUpperCase(Locale.ROOT));
                }
            }
            return miningLevel -> items[Math.clamp(miningLevel, 1, items.length) - 1];
        }
    }

    public static final class Builder {
        private final String id;
        private String displayName;
        private PartType primaryPart;
        private PartType secondaryPart;
        private PartType tertiaryPart;
        private List<String> partNames = List.of("Head", "Handle", "Binding");
        private final Map<Stat, Double> statMultipliers = new LinkedHashMap<>();
        private Stat durabilityStat = Stat.DURABILITY;
        private double durabilityMultiplier = 1.0;
        private boolean durabilityExplicit;
        private final Set<String> tags = new LinkedHashSet<>();
        private EquipmentSlotGroup attributeSlot = EquipmentSlotGroup.MAINHAND;
        private BaseItem baseItem;
        private BufferedImage primaryTexture;
        private BufferedImage secondaryTexture;
        private BufferedImage tertiaryTexture;
        private boolean primaryLayerFromPartIcon;
        private boolean sharedBrightness;
        private final Map<String, Layers> modelStates = new LinkedHashMap<>();
        private final Map<String, BufferedImage> modelStateOverlays = new LinkedHashMap<>();
        private ItemModelTemplate itemModelTemplate = ItemModelTemplate.DEFAULT;
        private String modelPath;
        private String itemModelParent = "minecraft:item/handheld";
        private EquipmentModel equipmentModel;

        private Builder(String id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        /***
         * @param displayName the name shown after the head's material on tools, e.g. "Hammer". Can use MiniMessage.
         *                    Defaults to the ID with each word capitalized.
         */
        public Builder displayName(String displayName) {
            this.displayName = displayName;
            return this;
        }

        /***
         * Sets the three parts the tool is made of. Each combination of parts can only make one tool type.
         * @param primary the head or blade, which counts fully towards the stats and sets the mining level
         * @param secondary the handle, which counts for half
         * @param tertiary the binding, which counts for half
         */
        public Builder parts(PartType primary, PartType secondary, PartType tertiary) {
            this.primaryPart = Objects.requireNonNull(primary, "primary");
            this.secondaryPart = Objects.requireNonNull(secondary, "secondary");
            this.tertiaryPart = Objects.requireNonNull(tertiary, "tertiary");
            return this;
        }

        /***
         * Sets what the parts are called in the Tool Inspector. Defaults to "Head", "Handle" and "Binding".
         * The lowercase names are also used for the layer texture files.
         */
        public Builder partNames(String primary, String secondary, String tertiary) {
            this.partNames = List.of(primary, secondary, tertiary);
            return this;
        }

        /***
         * Gives tools of this type a stat, at its value from the materials.
         */
        public Builder stat(Stat stat) {
            return stat(stat, 1.0);
        }

        /***
         * Gives tools of this type a stat.
         * @param multiplier multiplies the stat's value from the materials, e.g. 1.25 for an axe's attack damage
         */
        public Builder stat(Stat stat, double multiplier) {
            statMultipliers.put(Objects.requireNonNull(stat, "stat"), multiplier);
            return this;
        }

        /***
         * Gives tools of this type attack damage, the same as stat(Stat.ATTACK_DAMAGE, attackDamageMod).
         * @param attackDamageMod multiplies the attack damage from the materials. The sword is 1, the axe 1.25.
         */
        public Builder attackDamageMod(double attackDamageMod) {
            return stat(Stat.ATTACK_DAMAGE, attackDamageMod);
        }

        /***
         * Gives tools of this type attack speed, the same as stat(Stat.ATTACK_SPEED, attackSpeedMod).
         * @param attackSpeedMod multiplies the attack speed from the materials. The sword is 1, the pickaxe 0.75.
         */
        public Builder attackSpeedMod(double attackSpeedMod) {
            return stat(Stat.ATTACK_SPEED, attackSpeedMod);
        }

        /***
         * Sets which stat becomes the tool's max durability. Defaults to Stat.DURABILITY, multiplied by 1.
         * @param multiplier multiplies the stat's value from the materials
         */
        public Builder durability(Stat stat, double multiplier) {
            this.durabilityStat = Objects.requireNonNull(stat, "stat");
            this.durabilityMultiplier = multiplier;
            this.durabilityExplicit = true;
            return this;
        }

        /***
         * @param miningTool true if the tool digs blocks: it gets the mining speed stat and the "mining" tag, so it
         *                   gets modifiers for tools. Its base item should be a vanilla tool, which decides which blocks it mines quickly.
         */
        public Builder miningTool(boolean miningTool) {
            if (miningTool) {
                tags.add(TAG_MINING);
                statMultipliers.putIfAbsent(Stat.MINING_SPEED, 1.0);
            } else {
                tags.remove(TAG_MINING);
                statMultipliers.remove(Stat.MINING_SPEED);
            }
            return this;
        }

        /***
         * @param weapon true if the tool is a melee weapon: it gets the "weapon" tag, so it gets modifiers for weapons
         */
        public Builder weapon(boolean weapon) {
            if (weapon) {
                tags.add(TAG_WEAPON);
            } else {
                tags.remove(TAG_WEAPON);
            }
            return this;
        }

        /***
         * Adds tags, which modifiers use to pick the tools they go on (see TypeSets.withTag), e.g. "ranged".
         */
        public Builder tags(String... tags) {
            for (String tag : tags) {
                this.tags.add(tag.toLowerCase(Locale.ROOT));
            }
            return this;
        }

        /***
         * @param attributeSlot the slots the tool's attributes apply in, and where it counts towards custom attributes.
         *                      Defaults to the main hand. Armor uses its armor slot, e.g. EquipmentSlotGroup.HEAD.
         */
        public Builder attributeSlot(EquipmentSlotGroup attributeSlot) {
            this.attributeSlot = Objects.requireNonNull(attributeSlot, "attributeSlot");
            return this;
        }

        /***
         * @param baseItem the vanilla item the tool is made from at each mining level. Required.
         */
        public Builder baseItem(BaseItem baseItem) {
            this.baseItem = baseItem;
            return this;
        }

        /***
         * Sets the grayscale layers finished tools are drawn with, recolored with each part's material (see Textures).
         * Without them, the tool keeps its base item's vanilla look. Each layer should only have the pixels of its own part.
         */
        public Builder textures(BufferedImage primary, BufferedImage secondary, BufferedImage tertiary) {
            this.primaryTexture = primary;
            this.secondaryTexture = secondary;
            this.tertiaryTexture = tertiary;
            this.primaryLayerFromPartIcon = false;
            return this;
        }

        /***
         * Draws finished tools with the primary part's icon as the primary layer, like armor uses its frame,
         * and these as the other two layers. Without them, or if the primary part has no texture, the tool keeps
         * its base item's vanilla look.
         */
        public Builder texturesWithPartIcon(BufferedImage secondary, BufferedImage tertiary) {
            this.primaryTexture = null;
            this.secondaryTexture = secondary;
            this.tertiaryTexture = tertiary;
            this.primaryLayerFromPartIcon = true;
            return this;
        }

        /***
         * Recolors the three layers with one brightness range, so each layer stays as light or dark compared to the
         * others, instead of stretching each layer over all of the material's colors. Armor does this.
         */
        public Builder sharedBrightness(boolean sharedBrightness) {
            this.sharedBrightness = sharedBrightness;
            return this;
        }

        /***
         * Adds a model state: another set of layers the tool is drawn with in some situations, like a bow being pulled.
         * A model is generated for each state of each combination of materials, and the item model template decides
         * when each one is shown. Without a template, model states aren't shown.
         * @param name the state's name, only lowercase letters, numbers and _
         * @param primary the state's primary layer, or null to use the default one
         * @param secondary the state's secondary layer, or null to use the default one
         * @param tertiary the state's tertiary layer, or null to use the default one
         */
        public Builder modelState(String name, BufferedImage primary, BufferedImage secondary, BufferedImage tertiary) {
            if (!name.matches("[a-z0-9_]+") || name.equals(us.to.midensthings.dynamicTools.resourcepack.ResourcePackGenerator.DEFAULT_STATE)) {
                throw new IllegalArgumentException("Invalid model state name " + name);
            }
            modelStates.put(name, new Layers(primary, secondary, tertiary));
            return this;
        }

        /***
         * Adds a model state with an overlay: a texture drawn on top of the three layers as it is, without being
         * recolored, e.g. the arrow on a bow being pulled. See modelState(String, BufferedImage, BufferedImage, BufferedImage).
         */
        public Builder modelState(String name, BufferedImage primary, BufferedImage secondary, BufferedImage tertiary, BufferedImage overlay) {
            modelState(name, primary, secondary, tertiary);
            if (overlay != null) {
                modelStateOverlays.put(name, overlay);
            }
            return this;
        }

        /***
         * @param template puts the models of the model states together into the tool's item model. Defaults to only the default model.
         */
        public Builder itemModelTemplate(ItemModelTemplate template) {
            this.itemModelTemplate = Objects.requireNonNull(template, "template");
            return this;
        }

        /***
         * @param modelPath where the generated item model goes, under assets/dynamictools/items. Defaults to "tool/&lt;id&gt;".
         */
        public Builder modelPath(String modelPath) {
            this.modelPath = modelPath;
            return this;
        }

        /***
         * @param parent the parent of the generated models. Defaults to minecraft:item/handheld, which is held like a
         *               tool. minecraft:item/generated is held flat, like armor.
         */
        public Builder itemModelParent(String parent) {
            this.itemModelParent = Objects.requireNonNull(parent, "parent");
            return this;
        }

        /***
         * @param equipmentModel how tools of this type are drawn while worn. The base item has to be wearable,
         *                       or the tool gets an equippable component for its attribute slot.
         */
        public Builder equipment(EquipmentModel equipmentModel) {
            this.equipmentModel = equipmentModel;
            return this;
        }

        /***
         * @throws IllegalStateException if the parts or the base item aren't set, or the model path is invalid
         */
        public ToolType build() {
            if (primaryPart == null) {
                throw new IllegalStateException("Tool type " + id + " needs its parts set");
            }
            if (baseItem == null) {
                throw new IllegalStateException("Tool type " + id + " needs a base item");
            }
            if (modelPath != null && !modelPath.matches("[a-z0-9_]+(/[a-z0-9_]+)*")) {
                throw new IllegalStateException("Tool type " + id + " has an invalid model path " + modelPath);
            }
            return new ToolType(this);
        }
    }
}
