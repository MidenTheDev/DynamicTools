package us.to.midensthings.dynamicTools.tools;

import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.resourcepack.Textures;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/***
 * A kind of tool, weapon or armor piece and the three parts it's made of. The built-in tool types are the constants in
 * this class. Addons can add their own in their onLoad, after registering any new part types they use:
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
 */
public final class ToolType {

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

    // Armor (frame + core + binding = complete piece)
    // The armor mods give vanilla iron armor's points (2/6/5/2) from iron's armor stat of 2,
    // the durability mods are vanilla's per-piece durability (11/16/15/13) halved, as the parts add up to double the material's stat
    public static final ToolType HELMET = builtInArmor("helmet", EquipmentSlot.HEAD, 0.5, 5.5, PartType.HELMET_FRAME);
    public static final ToolType CHESTPLATE = builtInArmor("chestplate", EquipmentSlot.CHEST, 1.5, 8.0, PartType.CHESTPLATE_FRAME);
    public static final ToolType LEGGINGS = builtInArmor("leggings", EquipmentSlot.LEGS, 1.25, 7.5, PartType.LEGGINGS_FRAME);
    public static final ToolType BOOTS = builtInArmor("boots", EquipmentSlot.FEET, 0.5, 6.5, PartType.BOOTS_FRAME);

    /***
     * The built-in tool types
     */
    public static final List<ToolType> BUILT_IN = List.of(PICKAXE, AXE, SHOVEL, HOE, SWORD, MACE, SPEAR, HELMET, CHESTPLATE, LEGGINGS, BOOTS);

    private final String id;
    private final String displayName;
    private final double attackDamageMod;
    private final double attackSpeedMod;
    private final PartType primaryPart;
    private final PartType secondaryPart;
    private final PartType tertiaryPart;
    private final List<PartType> parts;
    private final boolean miningTool;
    private final boolean weapon;
    private final BaseItem baseItem;
    private final Layers layers;

    // Only used by armor
    private final EquipmentSlot armorSlot;
    private final double armorMod;
    private final double armorDurabilityMod;

    private ToolType(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName != null ? builder.displayName : defaultDisplayName(builder.id);
        this.attackDamageMod = builder.attackDamageMod;
        this.attackSpeedMod = builder.attackSpeedMod;
        this.primaryPart = builder.primaryPart;
        this.secondaryPart = builder.secondaryPart;
        this.tertiaryPart = builder.tertiaryPart;
        this.parts = List.of(primaryPart, secondaryPart, tertiaryPart);
        this.miningTool = builder.miningTool;
        this.weapon = builder.weapon;
        this.armorSlot = builder.armorSlot;
        this.armorMod = builder.armorMod;
        this.armorDurabilityMod = builder.armorDurabilityMod;
        this.baseItem = builder.baseItem != null ? builder.baseItem : BaseItem.armorTiered(armorItemName(armorSlot));

        // Armor icons use the frame's part icon as the frame layer
        BufferedImage primary = isArmor() ? primaryPart.getTexture() : builder.primaryTexture;
        this.layers = primary != null && builder.secondaryTexture != null && builder.tertiaryTexture != null
                ? new Layers(primary, builder.secondaryTexture, builder.tertiaryTexture)
                : null;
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

    private static ToolType builtInArmor(String id, EquipmentSlot slot, double armorMod, double armorDurabilityMod, PartType frame) {
        String folder = "textures/item/armor/" + id + "/";
        return builder(id)
                .armor(slot, armorMod, armorDurabilityMod)
                .parts(frame, PartType.ARMOR_CORE, PartType.ARMOR_BINDING)
                .armorTextures(Textures.builtIn(folder + "core.png"), Textures.builtIn(folder + "binding.png"))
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
     * @return true if this is a piece of armor rather than a tool or weapon
     */
    public boolean isArmor() {
        return armorSlot != null;
    }

    /***
     * @return the slot the armor is worn in, or null if this isn't armor
     */
    public EquipmentSlot getArmorSlot() {
        return armorSlot;
    }

    /***
     * @return the slots the tool's attributes apply in: its armor slot for armor, the main hand for everything else
     */
    public EquipmentSlotGroup getAttributeSlot() {
        return isArmor() ? armorSlot.getGroup() : EquipmentSlotGroup.MAINHAND;
    }

    public double getArmorMod() {
        return armorMod;
    }

    public double getArmorDurabilityMod() {
        return armorDurabilityMod;
    }

    public double getAttackDamageMod() {
        return attackDamageMod;
    }

    public double getAttackSpeedMod() {
        return attackSpeedMod;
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
     * @return true if this tool type digs blocks, and so has a mining speed. Modifiers for tools (TypeSets.onlyTools) go on these.
     */
    public boolean isMiningTool() {
        return miningTool;
    }

    /***
     * @return true if this tool type is a weapon. Modifiers for weapons (TypeSets.onlyWeapons) go on these.
     */
    public boolean isWeapon() {
        return weapon;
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

    public String getDisplayName() {
        return displayName;
    }

    /***
     * @return true if this is one of DynamicTools' own tool types
     */
    public boolean isBuiltIn() {
        return BUILT_IN.contains(this);
    }

    @Override
    public String toString() {
        return id;
    }

    private static String armorItemName(EquipmentSlot slot) {
        if (slot == null) {
            return null;
        }
        return switch (slot) {
            case HEAD -> "HELMET";
            case CHEST -> "CHESTPLATE";
            case LEGS -> "LEGGINGS";
            case FEET -> "BOOTS";
            default -> throw new IllegalArgumentException("Armor can only be worn on the head, chest, legs or feet");
        };
    }

    private static String defaultDisplayName(String id) {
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
     * The grayscale layers of a finished tool or piece of armor, positioned where each part sits on it.
     * For tools these are the head, handle and binding, for armor the frame, core and binding.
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
         * @return the leather, chainmail, iron or diamond armor for the mining level of the armor's frame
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
        private double attackDamageMod = 1.0;
        private double attackSpeedMod = 1.0;
        private PartType primaryPart;
        private PartType secondaryPart;
        private PartType tertiaryPart;
        private boolean miningTool;
        private boolean weapon;
        private BaseItem baseItem;
        private EquipmentSlot armorSlot;
        private double armorMod;
        private double armorDurabilityMod;
        private BufferedImage primaryTexture;
        private BufferedImage secondaryTexture;
        private BufferedImage tertiaryTexture;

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
         * @param primary the head, blade or armor frame, which counts fully towards the stats and sets the mining level
         * @param secondary the handle or armor core, which counts for half
         * @param tertiary the binding, which counts for half
         */
        public Builder parts(PartType primary, PartType secondary, PartType tertiary) {
            this.primaryPart = Objects.requireNonNull(primary, "primary");
            this.secondaryPart = Objects.requireNonNull(secondary, "secondary");
            this.tertiaryPart = Objects.requireNonNull(tertiary, "tertiary");
            return this;
        }

        /***
         * @param attackDamageMod multiplies the attack damage from the materials. The sword is 1, the axe 1.25. Defaults to 1.
         */
        public Builder attackDamageMod(double attackDamageMod) {
            this.attackDamageMod = attackDamageMod;
            return this;
        }

        /***
         * @param attackSpeedMod multiplies the attack speed from the materials. The sword is 1, the pickaxe 0.75. Defaults to 1.
         */
        public Builder attackSpeedMod(double attackSpeedMod) {
            this.attackSpeedMod = attackSpeedMod;
            return this;
        }

        /***
         * @param miningTool true if the tool digs blocks: it gets a mining speed, and modifiers for tools. Its base item
         *                   should be a vanilla tool, which decides which blocks it mines quickly.
         */
        public Builder miningTool(boolean miningTool) {
            this.miningTool = miningTool;
            return this;
        }

        /***
         * @param weapon true if the tool is a weapon, so it gets modifiers for weapons
         */
        public Builder weapon(boolean weapon) {
            this.weapon = weapon;
            return this;
        }

        /***
         * @param baseItem the vanilla item the tool is made from at each mining level. Required for tools and weapons.
         *                 Armor defaults to the vanilla armor for its slot (leather, chainmail, iron or diamond).
         */
        public Builder baseItem(BaseItem baseItem) {
            this.baseItem = baseItem;
            return this;
        }

        /***
         * Makes this a piece of armor. Armor has armor and armor toughness instead of attack damage and speed.
         * @param slot where it's worn: HEAD, CHEST, LEGS or FEET
         * @param armorMod multiplies the armor from the materials. The chestplate is 1.5, the helmet 0.5.
         * @param armorDurabilityMod multiplies the armor durability from the materials. The chestplate is 8, the helmet 5.5.
         */
        public Builder armor(EquipmentSlot slot, double armorMod, double armorDurabilityMod) {
            armorItemName(slot);
            this.armorSlot = slot;
            this.armorMod = armorMod;
            this.armorDurabilityMod = armorDurabilityMod;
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
            return this;
        }

        /***
         * Sets the core and binding layers of the armor's icon. The frame layer is the frame part's texture.
         * Without them, or if the frame part has no texture, the armor keeps its base item's vanilla look.
         */
        public Builder armorTextures(BufferedImage core, BufferedImage binding) {
            this.secondaryTexture = core;
            this.tertiaryTexture = binding;
            return this;
        }

        /***
         * @throws IllegalStateException if the parts aren't set, or a tool or weapon has no base item
         */
        public ToolType build() {
            if (primaryPart == null) {
                throw new IllegalStateException("Tool type " + id + " needs its parts set");
            }
            if (armorSlot == null && baseItem == null) {
                throw new IllegalStateException("Tool type " + id + " needs a base item");
            }
            return new ToolType(this);
        }
    }
}
