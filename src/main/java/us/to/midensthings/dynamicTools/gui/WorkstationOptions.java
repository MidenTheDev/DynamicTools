package us.to.midensthings.dynamicTools.gui;

import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;
import us.to.midensthings.dynamicTools.tools.ToolType;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/***
 * What a Part Crafter or Part Assembler accepts, and its title. The default (ALL) accepts every part, material and tool type.
 * For example, an anvil-like block that only assembles tools with metal heads, or a smeltery-like block that only
 * casts metal parts:
 * <pre>
 * WorkstationOptions metalOnly = WorkstationOptions.builder()
 *         .title("&lt;dark_gray&gt;Tool Forge")
 *         .materials("iron", "gold", "copper", "netherite")
 *         .build();
 * new PartAssembler(player, metalOnly).open(player);
 * </pre>
 * Register it as a Workstation to open it with /dt open, e.g. from a custom block.
 */
public final class WorkstationOptions {
    /***
     * Accepts every part, material and tool type, with the title from config.yml
     */
    public static final WorkstationOptions ALL = builder().build();

    private final String title;
    private final Predicate<PartType> parts;
    private final Predicate<ToolMaterial> materials;
    private final Predicate<ToolType> toolTypes;

    private WorkstationOptions(Builder builder) {
        this.title = builder.title;
        this.parts = builder.parts;
        this.materials = builder.materials;
        this.toolTypes = builder.toolTypes;
    }

    public static Builder builder() {
        return new Builder();
    }

    /***
     * @return the GUI's title in MiniMessage format, or null to use the title from config.yml
     */
    public String getTitle() {
        return title;
    }

    /***
     * @return true if the Part Crafter can make this part type, and the Part Assembler accepts it
     */
    public boolean allows(PartType partType) {
        return parts.test(partType);
    }

    /***
     * @return true if the Part Crafter accepts this material, and the Part Assembler accepts parts made of it
     */
    public boolean allows(ToolMaterial material) {
        return materials.test(material);
    }

    /***
     * @return true if the Part Assembler can assemble this tool type. Its parts also have to be allowed.
     */
    public boolean allows(ToolType toolType) {
        return toolTypes.test(toolType) && toolType.getParts().stream().allMatch(this::allows);
    }

    /***
     * @return the registered part types this allows, in the order they were registered
     */
    public List<PartType> getAllowedPartTypes() {
        return PartType.values().stream().filter(this::allows).toList();
    }

    /***
     * @return the registered tool types this allows, in the order they were registered
     */
    public List<ToolType> getAllowedToolTypes() {
        return ToolType.values().stream().filter(this::allows).toList();
    }

    public static final class Builder {
        private String title;
        private Predicate<PartType> parts = partType -> true;
        private Predicate<ToolMaterial> materials = material -> true;
        private Predicate<ToolType> toolTypes = toolType -> true;

        private Builder() {
        }

        /***
         * @param title the GUI's title in MiniMessage format. Defaults to the title in config.yml.
         */
        public Builder title(String title) {
            this.title = title;
            return this;
        }

        /***
         * Only accepts these part types. Defaults to every part type.
         */
        public Builder parts(Collection<PartType> partTypes) {
            Set<PartType> allowed = Set.copyOf(partTypes);
            this.parts = allowed::contains;
            return this;
        }

        /***
         * Only accepts these part types. Defaults to every part type.
         */
        public Builder parts(PartType... partTypes) {
            return parts(List.of(partTypes));
        }

        /***
         * Only accepts the part types that match the filter. Defaults to every part type.
         */
        public Builder partFilter(Predicate<PartType> filter) {
            this.parts = filter;
            return this;
        }

        /***
         * Only accepts the materials with these IDs from materials.yml. IDs are used rather than the materials themselves
         * so the list still works after /dt reload, which replaces the materials. Defaults to every material.
         */
        public Builder materials(Collection<String> materialIds) {
            Set<String> allowed = materialIds.stream().map(id -> id.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
            this.materials = material -> allowed.contains(material.getId());
            return this;
        }

        /***
         * Only accepts the materials with these IDs from materials.yml. Defaults to every material.
         */
        public Builder materials(String... materialIds) {
            return materials(List.of(materialIds));
        }

        /***
         * Only accepts the materials that match the filter, e.g. the ones with some custom-data. Defaults to every material.
         */
        public Builder materialFilter(Predicate<ToolMaterial> filter) {
            this.materials = filter;
            return this;
        }

        /***
         * Only assembles these tool types. Defaults to every tool type whose parts are allowed.
         */
        public Builder toolTypes(Collection<ToolType> toolTypes) {
            Set<ToolType> allowed = Set.copyOf(toolTypes);
            this.toolTypes = allowed::contains;
            return this;
        }

        /***
         * Only assembles these tool types. Defaults to every tool type whose parts are allowed.
         */
        public Builder toolTypes(ToolType... toolTypes) {
            return toolTypes(List.of(toolTypes));
        }

        /***
         * Only assembles the tool types that match the filter, e.g. type -> type.hasTag("armor"). Defaults to every tool type whose parts are allowed.
         */
        public Builder toolTypeFilter(Predicate<ToolType> filter) {
            this.toolTypes = filter;
            return this;
        }

        public WorkstationOptions build() {
            return new WorkstationOptions(this);
        }
    }
}
