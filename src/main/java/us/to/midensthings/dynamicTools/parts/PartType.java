package us.to.midensthings.dynamicTools.parts;

import net.kyori.adventure.key.Key;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.resourcepack.TextureRecolorer;
import us.to.midensthings.dynamicTools.resourcepack.Textures;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/***
 * A kind of part, like a pickaxe head or a handle. The built-in part types are the constants in this class.
 * Addons can add their own in their onLoad with:
 * <pre>
 * PartType hammerHead = PartType.builder("hammer_head")
 *         .displayName("Hammer Head")
 *         .materialCost(4)
 *         .texture(Textures.read(MyAddon.class, "textures/hammer_head.png"))
 *         .itemModel("minecraft:flint")
 *         .build();
 * plugin.getPartTypeRegistry().register(hammerHead);
 * </pre>
 * and use them in their own tool types (see ToolType).
 */
public final class PartType {
    // Material cost is how many material items the Part Crafter uses to make one of the part,
    // before the material's material-cost-ratio is applied.
    // Tool heads match the vanilla recipe's material count.

    // Common
    public static final PartType BINDING = builtIn("binding", 1, "binding", "minecraft:string");
    public static final PartType HANDLE = builtIn("handle", 1, "handle", "minecraft:stick");

    // Tools (handle + binding + tool head = complete piece)
    public static final PartType PICKAXE_HEAD = builtIn("pickaxe_head", 3, "pickaxe_head", "minecraft:flint");
    public static final PartType AXE_HEAD = builtIn("axe_head", 3, "axe_head", "minecraft:flint");
    public static final PartType HOE_HEAD = builtIn("hoe_head", 2, "hoe_head", "minecraft:flint");
    public static final PartType SHOVEL_HEAD = builtIn("shovel_head", 1, "shovel_head", "minecraft:flint");

    // Weapons (handle + binding + weapon head = complete piece)
    public static final PartType SWORD_BLADE = builtIn("sword_blade", 2, "blade", "minecraft:iron_ingot");
    public static final PartType SPEAR_HEAD = builtIn("spear_head", 1, "spear_head", "minecraft:flint");
    public static final PartType MACE_CORE = builtIn("mace_core", 1, "mace_core", "minecraft:heavy_core");

    // Armor parts are in the official DTArmorAddon

    /***
     * The built-in part types, in the order the Part Crafter shows them
     */
    public static final List<PartType> BUILT_IN = List.of(BINDING, HANDLE, PICKAXE_HEAD, AXE_HEAD, HOE_HEAD, SHOVEL_HEAD,
            SWORD_BLADE, SPEAR_HEAD, MACE_CORE);

    private final String id;
    private final String displayName;
    private final int materialCost;
    private final BufferedImage texture;
    private final Key itemModel;
    private final TextureRecolorer.ColorRange colorRange;
    private final Predicate<String> defaultMaterials;

    private PartType(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName != null ? builder.displayName : defaultDisplayName(builder.id);
        this.materialCost = builder.materialCost;
        this.texture = builder.texture;
        this.itemModel = builder.itemModel;
        this.colorRange = builder.colorRange;
        this.defaultMaterials = builder.defaultMaterials;
    }

    private static PartType builtIn(String id, int materialCost, String texture, String itemModel) {
        return builder(id)
                .materialCost(materialCost)
                .texture(Textures.builtIn("textures/item/base_" + texture + ".png"))
                .itemModel(itemModel)
                .build();
    }

    /***
     * Starts a new part type. Register it with plugin.getPartTypeRegistry().register in an addon's onLoad.
     * @param id the part type's unique ID, used in materials.yml and the commands. Only lowercase letters, numbers and _.
     */
    public static Builder builder(String id) {
        return new Builder(id);
    }

    /***
     * @return the part type with this ID (any case), or null if there isn't one
     */
    public static PartType fromId(String id) {
        return DynamicTools.getPlugin(DynamicTools.class).getPartTypeRegistry().get(id);
    }

    /***
     * @return every registered part type, the built-in ones first, in the order they were registered
     */
    public static List<PartType> values() {
        return DynamicTools.getPlugin(DynamicTools.class).getPartTypeRegistry().getPartTypes();
    }

    /***
     * @return the part type's unique ID, e.g. "pickaxe_head"
     */
    public String getId() {
        return id;
    }

    /***
     * @return the ID in uppercase, e.g. "PICKAXE_HEAD". This is what's stored on part items, the same as the
     * enum constant names part types used to have, so parts made before part types could be added still stack with new ones.
     */
    public String name() {
        return id.toUpperCase(Locale.ROOT);
    }

    /***
     * @return the name shown after the material's name on part items, e.g. "Pickaxe Head". Can use MiniMessage.
     */
    public String getDisplayName() {
        return displayName;
    }

    /***
     * @return how many material items the Part Crafter uses for one of this part, before the material's material-cost-ratio
     */
    public int getMaterialCost() {
        return materialCost;
    }

    /***
     * @return the grayscale texture part items are recolored from, or null if the part has none and uses its item model
     */
    public BufferedImage getTexture() {
        return texture;
    }

    /***
     * @return the item model the part's item uses when it has no generated texture, e.g. minecraft:flint
     */
    public Key getItemModel() {
        return itemModel;
    }

    /***
     * @return which of a material's colors the part's icon is recolored with
     */
    public TextureRecolorer.ColorRange getColorRange() {
        return colorRange;
    }

    /***
     * @return true if materials can make this part without listing it in materials.yml. Materials with a
     * part-whitelist only make the parts in it, and any material can make it if it's in its extra-parts.
     * @param materialId the material's ID in materials.yml
     */
    public boolean isDefaultFor(String materialId) {
        return defaultMaterials.test(materialId.toLowerCase(Locale.ROOT));
    }

    /***
     * @return true if this is one of DynamicTools' own part types
     */
    public boolean isBuiltIn() {
        return BUILT_IN.contains(this);
    }

    @Override
    public String toString() {
        return id;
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

    public static final class Builder {
        private final String id;
        private String displayName;
        private int materialCost = 1;
        private BufferedImage texture;
        private Key itemModel = Key.key("minecraft", "flint");
        private TextureRecolorer.ColorRange colorRange = TextureRecolorer.ColorRange.FULL;
        private Predicate<String> defaultMaterials = materialId -> true;

        private Builder(String id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        /***
         * @param displayName the name shown after the material's name on part items. Can use MiniMessage.
         *                    Defaults to the ID with each word capitalized, e.g. "Hammer Head" for hammer_head.
         */
        public Builder displayName(String displayName) {
            this.displayName = displayName;
            return this;
        }

        /***
         * @param materialCost how many material items the Part Crafter uses for one of this part, before the material's
         *                     material-cost-ratio. At least 1. Defaults to 1.
         */
        public Builder materialCost(int materialCost) {
            if (materialCost < 1) {
                throw new IllegalArgumentException("A part's material cost has to be at least 1");
            }
            this.materialCost = materialCost;
            return this;
        }

        /***
         * @param texture the grayscale texture part items are recolored from with each material's colors, see Textures.
         *                Without one, the part has no generated textures and uses its item model.
         */
        public Builder texture(BufferedImage texture) {
            this.texture = texture;
            return this;
        }

        /***
         * @param itemModel the model of the part's custom item, used when the part has no generated texture, e.g. "minecraft:flint".
         *                  Defaults to minecraft:flint.
         */
        public Builder itemModel(String itemModel) {
            this.itemModel = Key.key(itemModel);
            return this;
        }

        /***
         * @param colorRange which of each material's colors the part's icon is recolored with. Defaults to FULL.
         *                   Armor frames use DARK_ONLY, which makes them stand out from the core.
         */
        public Builder colorRange(TextureRecolorer.ColorRange colorRange) {
            this.colorRange = Objects.requireNonNull(colorRange, "colorRange");
            return this;
        }

        /***
         * Only lets these materials make the part by default, e.g. defaultMaterials("string") for a bowstring.
         * Server owners can still let other materials make it by adding it to their extra-parts or part-whitelist
         * in materials.yml. Without this, every material can make the part unless it blacklists it.
         * @param materialIds the IDs of the materials in materials.yml
         */
        public Builder defaultMaterials(String... materialIds) {
            Set<String> ids = lowercase(materialIds);
            this.defaultMaterials = ids::contains;
            return this;
        }

        /***
         * Lets every material make the part by default except these, e.g. excludeMaterials("wood", "stone") for armor.
         * Server owners can still let them make it with extra-parts or part-whitelist in materials.yml.
         * @param materialIds the IDs of the materials in materials.yml
         */
        public Builder excludeMaterials(String... materialIds) {
            Set<String> ids = lowercase(materialIds);
            this.defaultMaterials = materialId -> !ids.contains(materialId);
            return this;
        }

        /***
         * Decides which materials can make the part by default, from their IDs (in lowercase).
         * See defaultMaterials and excludeMaterials for the common cases.
         */
        public Builder defaultMaterialFilter(Predicate<String> filter) {
            this.defaultMaterials = Objects.requireNonNull(filter, "filter");
            return this;
        }

        private static Set<String> lowercase(String... ids) {
            return java.util.Arrays.stream(ids).map(id -> id.toLowerCase(Locale.ROOT)).collect(java.util.stream.Collectors.toUnmodifiableSet());
        }

        public PartType build() {
            return new PartType(this);
        }
    }
}
