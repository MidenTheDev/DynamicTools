package us.to.midensthings.dynamicTools.resourcepack;

import us.to.midensthings.dynamicTools.modifiers.PartSlot;
import us.to.midensthings.dynamicTools.tools.ToolType;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/***
 * How tools are drawn while they're worn, like armor on a player. Give it to tool types with ToolType.Builder.equipment.
 * Tool types that share an EquipmentModel share its generated equipment assets: a helmet and a chestplate made of the
 * same three materials use the same asset, like vanilla armor.
 * <pre>
 * EquipmentModel armor = EquipmentModel.builder("armor")
 *         .layers("humanoid", frame, core, binding)
 *         .layers("humanoid_leggings", leggingsFrame, leggingsCore, leggingsBinding)
 *         .build();
 * </pre>
 * Each layer is recolored with the material of the matching part. Every layer of every layer type is recolored with
 * one brightness range, so a shade gets the same color everywhere.
 */
public final class EquipmentModel {
    private final String id;
    private final Map<String, ToolType.Layers> layers;
    private final TextureRecolorer.ColorRange[] colorRanges;
    private final List<PartSlot> drawOrder;

    private EquipmentModel(Builder builder) {
        this.id = builder.id;
        this.layers = Collections.unmodifiableMap(new LinkedHashMap<>(builder.layers));
        this.colorRanges = builder.colorRanges.clone();
        this.drawOrder = builder.drawOrder;
    }

    /***
     * @param id the name of the folder its equipment assets are generated in, assets/dynamictools/equipment/&lt;id&gt;.
     *           Only lowercase letters, numbers and _.
     */
    public static Builder builder(String id) {
        return new Builder(id);
    }

    public String getId() {
        return id;
    }

    /***
     * @return the layers for each equipment layer type, e.g. humanoid and humanoid_leggings for armor
     */
    public Map<String, ToolType.Layers> getLayers() {
        return layers;
    }

    /***
     * @return which of a material's colors the layer of this part is recolored with
     */
    public TextureRecolorer.ColorRange getColorRange(PartSlot slot) {
        return colorRanges[slot.ordinal()];
    }

    /***
     * @return the order the layers are drawn in, the first at the back
     */
    public List<PartSlot> getDrawOrder() {
        return drawOrder;
    }

    public static final class Builder {
        private final String id;
        private final Map<String, ToolType.Layers> layers = new LinkedHashMap<>();
        private final TextureRecolorer.ColorRange[] colorRanges = {
                TextureRecolorer.ColorRange.FULL, TextureRecolorer.ColorRange.FULL, TextureRecolorer.ColorRange.FULL};
        private List<PartSlot> drawOrder = List.of(PartSlot.SECONDARY, PartSlot.PRIMARY, PartSlot.TERTIARY);

        private Builder(String id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        /***
         * Adds the grayscale textures of one equipment layer type, like vanilla's equipment textures.
         * @param layerType the vanilla layer type, e.g. humanoid, humanoid_leggings or wolf_body
         * @param primary the layer recolored with the primary part's material
         * @param secondary the layer recolored with the secondary part's material
         * @param tertiary the layer recolored with the tertiary part's material
         */
        public Builder layers(String layerType, BufferedImage primary, BufferedImage secondary, BufferedImage tertiary) {
            if (primary != null && secondary != null && tertiary != null) {
                layers.put(Objects.requireNonNull(layerType, "layerType"), new ToolType.Layers(primary, secondary, tertiary));
            }
            return this;
        }

        /***
         * Sets which of a material's colors each layer is recolored with. Defaults to FULL for all three.
         */
        public Builder colorRanges(TextureRecolorer.ColorRange primary, TextureRecolorer.ColorRange secondary, TextureRecolorer.ColorRange tertiary) {
            colorRanges[0] = Objects.requireNonNull(primary);
            colorRanges[1] = Objects.requireNonNull(secondary);
            colorRanges[2] = Objects.requireNonNull(tertiary);
            return this;
        }

        /***
         * Sets the order the layers are drawn in, the first at the back. Defaults to secondary, primary, tertiary,
         * the same as the item icons.
         */
        public Builder drawOrder(PartSlot first, PartSlot second, PartSlot third) {
            List<PartSlot> order = List.of(first, second, third);
            if (order.stream().distinct().count() != 3) {
                throw new IllegalArgumentException("The draw order needs each part slot once");
            }
            this.drawOrder = order;
            return this;
        }

        /***
         * @throws IllegalArgumentException if the ID is invalid
         */
        public EquipmentModel build() {
            if (!id.matches("[a-z0-9_]+")) {
                throw new IllegalArgumentException("Invalid equipment model ID " + id + ", only lowercase letters, numbers and _ are allowed");
            }
            return new EquipmentModel(this);
        }
    }
}
