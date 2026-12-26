package us.to.midensthings.dynamicTools.tools;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.persistence.PersistentDataContainerView;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.modifiers.Modifier;
import us.to.midensthings.dynamicTools.modifiers.PartSlot;
import us.to.midensthings.dynamicTools.modifiers.StatModifier;
import us.to.midensthings.dynamicTools.resourcepack.ResourcePackGenerator;
import us.to.midensthings.dynamicTools.util.NamespacedKeys;
import us.to.midensthings.dynamicTools.util.RomanNumerals;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class Tool {
    private static final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);

    // Same number format vanilla uses for attribute tooltips
    public static final DecimalFormat STAT_FORMAT = new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private final ItemStack item;

    private final ToolType toolType;

    private int miningLevel;

    private final ToolMaterial primaryMaterial;
    private final ToolMaterial secondaryMaterial;
    private final ToolMaterial tertiaryMaterial;

    // Map of modifiers and their levels
    private Map<Modifier,Integer> modifiers;
    // Modifiers added on top of the materials' modifiers, e.g. with /dt addModifier
    private Map<Modifier,Integer> bonusModifiers;
    // The tool's final stats, after modifiers
    private ToolStats stats;


    /* Mining Levels
    1 = Wood
    2 = Stone
    3 = Iron
    4 = Diamond
    5+ -> set to diamond
     */

    /***
     * Constructs a toll from the given ToolType and Materials. Does not check if the materials are valid for the tool in question.
     * @param toolType
     * @param primaryMaterial
     * @param secondaryMaterial
     * @param tertiaryMaterial
     */
    public Tool(ToolType toolType, ToolMaterial primaryMaterial, ToolMaterial secondaryMaterial, ToolMaterial tertiaryMaterial) {
        this(toolType, primaryMaterial, secondaryMaterial, tertiaryMaterial, Map.of());
    }

    /***
     * Constructs a tool with extra modifiers on top of the ones from its materials. Bonus modifiers always apply,
     * even to tool types they aren't valid for, and add their levels to the same modifier from the materials.
     * Does not check if the materials are valid for the tool in question.
     */
    public Tool(ToolType toolType, ToolMaterial primaryMaterial, ToolMaterial secondaryMaterial, ToolMaterial tertiaryMaterial,
                Map<Modifier,Integer> bonusModifiers) {
        this.toolType = toolType;
        this.primaryMaterial = primaryMaterial;
        this.secondaryMaterial = secondaryMaterial;
        this.tertiaryMaterial = tertiaryMaterial;

        // Modifiers are worked out first, as some change the mining level, which picks the base item
        this.modifiers = collectModifiers(toolType, primaryMaterial, secondaryMaterial, tertiaryMaterial);
        this.bonusModifiers = new LinkedHashMap<>(bonusModifiers);
        bonusModifiers.forEach((modifier, level) -> modifiers.merge(modifier, level, Integer::sum));

        int startingMiningLevel = primaryMaterial.getMiningLevel();
        for (Map.Entry<Modifier, Integer> entry : modifiers.entrySet()) {
            startingMiningLevel = entry.getKey().modifyMiningLevel(startingMiningLevel, entry.getValue());
        }
        this.miningLevel = startingMiningLevel;


        // Construct item
        // The vanilla item of the mining level's tier, which sets how it mines, its sounds and its enchantability.
        // 1 or lower (including a material with no miningLevel set) is wood, 4 and up is diamond.
        this.item = ItemStack.of(toolType.getBaseItem(miningLevel));
        item.editPersistentDataContainer(pdc -> {
            pdc.set(NamespacedKeys.toolType, PersistentDataType.STRING, toolType.name());
            pdc.set(NamespacedKeys.primaryMaterial, PersistentDataType.STRING, primaryMaterial.getId());
            pdc.set(NamespacedKeys.secondaryMaterial, PersistentDataType.STRING, secondaryMaterial.getId());
            pdc.set(NamespacedKeys.tertiaryMaterial, PersistentDataType.STRING, tertiaryMaterial.getId());

            // Custom data from the materials, binding first and head last, so the head's value wins if two materials set the same key
            for (ToolMaterial material : List.of(tertiaryMaterial, secondaryMaterial, primaryMaterial)) {
                material.getCustomData().forEach(data -> data.apply(pdc));
            }
        });

        /*
        Stat formula, the same for every stat
        Tool Type Multiplier X (Head Material Stat + 1/2 handle material Stat + 1/2 binding material Stat) X (Mean stat multiplier across all parts)
        Durability is rounded down once modifiers have been applied.
         */
        ToolStats stats = new ToolStats(toolType);
        for (Stat stat : toolType.getStats()) {
            stats.init(stat, calculate(toolType, stat, primaryMaterial, secondaryMaterial, tertiaryMaterial));
        }

        // Apply modifiers to the stats from the materials
        plugin.getModifierManager().setBonusModifiers(item, this.bonusModifiers);
        // Custom attributes are weighted like attack damage (see CustomAttribute.calculate), before modifiers so they can change them
        for (CustomAttribute attribute : plugin.getCustomAttributes().values()) {
            // Only the tool types listed in the attribute's valid-tool-types get it
            if (!attribute.appliesTo(toolType)) {
                continue;
            }
            Double value = attribute.calculate(primaryMaterial, secondaryMaterial, tertiaryMaterial);
            if (value != null) {
                stats.setCustomAttribute(attribute.id(), value);
            }
        }
        modifiers.forEach((modifier, level) -> {
            if (modifier instanceof StatModifier statModifier) {
                statModifier.apply(stats, level);
            }
        });
        plugin.getModifierManager().setModifiers(item, modifiers);
        this.stats = stats;

        // Store the custom attributes and stored stats for other plugins and addons to read
        item.editPersistentDataContainer(pdc -> {
            stats.getCustomAttributes().forEach((id, value) -> {
                CustomAttribute attribute = plugin.getCustomAttributes().get(id);
                // Also checked here in case a modifier set an attribute this tool type doesn't get
                if (attribute != null && attribute.appliesTo(toolType)) {
                    pdc.set(attribute.key(), PersistentDataType.DOUBLE, value);
                }
            });
            for (Stat stat : toolType.getStats()) {
                if (stat.getStorageKey() != null) {
                    pdc.set(stat.getStorageKey(), PersistentDataType.DOUBLE, stats.get(stat));
                }
            }
        });

        // Attributes from the stats that are vanilla attributes, then the extra attributes from modifiers
        EquipmentSlotGroup attributeSlot = toolType.getAttributeSlot();
        ItemAttributeModifiers.Builder mods = ItemAttributeModifiers.itemAttributes();
        for (Stat stat : toolType.getStats()) {
            if (stat.getAttribute() == null || isHidden(stat, stats)) {
                continue;
            }
            mods.addModifier(stat.getAttribute(), new AttributeModifier(stat.getAttributeKey(toolType),
                    stats.get(stat) - stat.getAttributeBase(), AttributeModifier.Operation.ADD_NUMBER, attributeSlot));
        }
        List<ToolStats.ExtraAttribute> extraAttributes = stats.getExtraAttributes();
        for (int i = 0; i < extraAttributes.size(); i++) {
            ToolStats.ExtraAttribute extra = extraAttributes.get(i);
            mods.addModifier(extra.attribute(), new AttributeModifier(new NamespacedKey(plugin, "tool_modifier_" + i), extra.amount(),
                    extra.operation(), attributeSlot));
        }
        item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, mods.build());

        item.setData(DataComponentTypes.MAX_DAMAGE, Math.max(1, (int) Math.floor(stats.getDurability())));

        // Dig speed lives on the tool component's rules, so rebuild the base item's rules with the new speed.
        // Rules without a speed (the incorrect_for_X_tool drop deny list) keep the mining level of the base item.
        if (toolType.hasStat(Stat.MINING_SPEED)) {
            io.papermc.paper.datacomponent.item.Tool baseTool = item.getData(DataComponentTypes.TOOL);
            if (baseTool != null) {
                float digSpeed = (float) stats.getDigSpeed();
                List<io.papermc.paper.datacomponent.item.Tool.Rule> rules = new ArrayList<>();
                for (io.papermc.paper.datacomponent.item.Tool.Rule rule : baseTool.rules()) {
                    rules.add(rule.speed() == null ? rule
                            : io.papermc.paper.datacomponent.item.Tool.rule(rule.blocks(), digSpeed, rule.correctForDrops()));
                }
                item.setData(DataComponentTypes.TOOL, io.papermc.paper.datacomponent.item.Tool.tool()
                        .defaultMiningSpeed(baseTool.defaultMiningSpeed())
                        .damagePerBlock(baseTool.damagePerBlock())
                        .canDestroyBlocksInCreative(baseTool.canDestroyBlocksInCreative())
                        .addRules(rules)
                        .build());
            }
        }

        // Set ItemMeta values for the item:
        ItemMeta meta = item.getItemMeta();
        meta.customName(generateDisplayNameComponent());
        item.setItemMeta(meta);

        // Hide the vanilla attribute tooltip and redraw it in the lore so the stats that aren't attributes can sit in the same block.
        // Modifiers go above the attributes, where vanilla shows enchantments.
        List<Component> lore = new ArrayList<>();
        modifiers.forEach((modifier, level) -> lore.add(modifierLine(modifier, level)));
        lore.add(Component.empty());
        // e.g. "When in Main Hand:" or "When on Head:"
        lore.add(Component.translatable("item.modifiers." + attributeSlot, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        for (Stat stat : toolType.getStats()) {
            if (isHidden(stat, stats)) {
                continue;
            }
            switch (stat.getDisplay()) {
                case BASE -> lore.add(statLine(stats.get(stat), stat.getLoreName()));
                case BONUS -> lore.add(attributeLine(stats.get(stat), AttributeModifier.Operation.ADD_NUMBER, stat.getLoreName()));
                case HIDDEN -> {
                }
            }
        }
        for (ToolStats.ExtraAttribute extra : extraAttributes) {
            lore.add(attributeLine(extra.amount(), extra.operation(), Component.translatable(extra.attribute())));
        }
        stats.getCustomAttributes().forEach((id, value) -> {
            CustomAttribute attribute = plugin.getCustomAttributes().get(id);
            if (attribute != null && attribute.displayOnTools() && attribute.appliesTo(toolType)) {
                lore.add(customAttributeLine(attribute, value, toolType));
            }
        });
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS)
                .build());

        ResourcePackGenerator.applyToolModel(item, toolType, primaryMaterial, secondaryMaterial, tertiaryMaterial);

        modifiers.forEach((modifier, level) -> modifier.applyToItem(item, level));
    }

    /***
     * Works out a stat from the three materials:
     * tool type multiplier X (primary + 1/2 secondary + 1/2 tertiary) X (mean multiplier of the three)
     */
    public static double calculate(ToolType toolType, Stat stat, ToolMaterial primary, ToolMaterial secondary, ToolMaterial tertiary) {
        double weighted = primary.getStat(stat) + 0.5 * secondary.getStat(stat) + 0.5 * tertiary.getStat(stat);
        double meanMultiplier = (primary.getStatMultiplier(stat) + secondary.getStatMultiplier(stat) + tertiary.getStatMultiplier(stat)) / 3;
        return toolType.getStatMultiplier(stat) * weighted * meanMultiplier;
    }

    /***
     * @return true if the stat is left out of the lore and attributes, because it's hideWhenZero and the tool's value is 0
     */
    private static boolean isHidden(Stat stat, ToolStats stats) {
        return stat.isHiddenWhenZero() && Math.abs(stats.get(stat)) < 1.0E-9;
    }

    /***
     * Gets the modifiers from the tool's materials that apply to this tool type and the parts the materials are in.
     * Levels from different materials add together, but a material used in more than one part only counts once,
     * as long as one of its parts is valid for the modifier.
     * @param materials the primary, secondary and tertiary materials, in that order
     */
    private static Map<Modifier,Integer> collectModifiers(ToolType toolType, ToolMaterial... materials) {
        // Every part each material is used in
        Map<ToolMaterial, Set<PartSlot>> materialSlots = new LinkedHashMap<>();
        for (int i = 0; i < materials.length; i++) {
            materialSlots.computeIfAbsent(materials[i], material -> EnumSet.noneOf(PartSlot.class)).add(PartSlot.fromIndex(i));
        }

        Map<Modifier,Integer> modifiers = new LinkedHashMap<>();
        materialSlots.forEach((material, slots) -> material.getModifiers().forEach((modifier, level) -> {
            if (slots.stream().anyMatch(slot -> modifier.appliesTo(toolType, slot))) {
                modifiers.merge(modifier, level, Integer::sum);
            }
        }));
        return modifiers;
    }

    /***
     * Formats a modifier like a vanilla enchantment line, e.g. "Reinforced IV" in gray.
     */
    private static Component modifierLine(Modifier modifier, int level) {
        // The numeral goes inside the MiniMessage string so it gets the same formatting as the end of the name
        return MiniMessage.miniMessage().deserialize(modifier.getDisplayName() + " " + RomanNumerals.toRoman(level))
                .colorIfAbsent(NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false);
    }

    /***
     * Formats an attribute like a vanilla attribute modifier line, e.g. " +0.5 Entity Interaction Range" in blue,
     * or red for a negative amount.
     */
    private static Component attributeLine(double amount, AttributeModifier.Operation operation, Component name) {
        int op = operation.ordinal();
        // Vanilla shows the multiply operations as percentages
        double shown = op == 0 ? amount : amount * 100;
        boolean positive = shown >= 0;
        return Component.space()
                .append(Component.translatable("attribute.modifier." + (positive ? "plus." : "take.") + op,
                        Component.text(STAT_FORMAT.format(Math.abs(shown))), name))
                .color(positive ? NamedTextColor.BLUE : NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false);
    }

    /***
     * Formats a custom attribute's display-name (MiniMessage) with %final_value% replaced by its value.
     * Without its own color it matches the tool's other stats: dark green if the tool type shows any stats as dark green
     * base stats (tools and weapons), e.g. " 1.5 Example Speed", otherwise blue, like vanilla's armor lines.
     */
    private static Component customAttributeLine(CustomAttribute attribute, double value, ToolType toolType) {
        String line = attribute.displayName().replace("%final_value%", STAT_FORMAT.format(value));
        boolean baseStats = toolType.getStats().stream().anyMatch(stat -> stat.getDisplay() == Stat.Display.BASE);
        return Component.space()
                .append(MiniMessage.miniMessage().deserialize(line))
                .colorIfAbsent(baseStats ? NamedTextColor.DARK_GREEN : NamedTextColor.BLUE)
                .decoration(TextDecoration.ITALIC, false);
    }

    /***
     * Formats a stat the same way as a vanilla "When in Main Hand:" attribute line, e.g. " 4 Attack Damage" in dark green.
     */
    private static Component statLine(double value, Component name) {
        return Component.space()
                .append(Component.translatable("attribute.modifier.equals.0", Component.text(STAT_FORMAT.format(value)), name))
                .color(NamedTextColor.DARK_GREEN)
                .decoration(TextDecoration.ITALIC, false);
    }

    /***
     * Constructs a tool from the given ToolType and Materials if the materials are valid.
     * @param toolType The type of tool being constructed
     * @param primaryMaterial the head or blade material
     * @param secondaryMaterial the handle material
     * @param tertiaryMaterial the binding material
     * @return a new Tool object, or null if the materials are invalid.
     */
    public static Tool constructTool(ToolType toolType, ToolMaterial primaryMaterial, ToolMaterial secondaryMaterial, ToolMaterial tertiaryMaterial) {
        if (!primaryMaterial.getValidParts().contains(toolType.getPrimaryPart())) {
            return null;
        }
        if (!secondaryMaterial.getValidParts().contains(toolType.getSecondaryPart())) {
            return null;
        }
        if (!tertiaryMaterial.getValidParts().contains(toolType.getTertiaryPart())) {
            return null;
        }
        return new Tool(toolType, primaryMaterial, secondaryMaterial, tertiaryMaterial);
    }

    public Component generateDisplayNameComponent() {
        return MiniMessage.miniMessage().deserialize(generateDisplayNameString());
    }

    public String generateDisplayNameString() {
        return primaryMaterial.getDisplayName() + " " + toolType.getDisplayName();
    }

    public ItemStack getItemStack() {
        return item;
    }

    /***
     * @return the tool's final stats, after its materials and modifiers
     */
    public ToolStats getStats() {
        return stats;
    }

    public ToolType getToolType() {
        return toolType;
    }

    public int getMiningLevel() {
        return miningLevel;
    }

    public ToolMaterial getPrimaryMaterial() {
        return primaryMaterial;
    }

    public ToolMaterial getSecondaryMaterial() {
        return secondaryMaterial;
    }

    public ToolMaterial getTertiaryMaterial() {
        return tertiaryMaterial;
    }

    public Map<Modifier, Integer> getModifiers() {
        return modifiers;
    }

    public Map<Modifier, Integer> getBonusModifiers() {
        return bonusModifiers;
    }

    /***
     * Rebuilds a tool from the tool type, materials and bonus modifiers stored on its item, with the current materials.yml stats.
     * @param bonusModifiers the bonus modifiers for the rebuilt tool, or null to keep the item's bonus modifiers
     * @return the rebuilt tool, or null if the item isn't a tool or one of its materials no longer exists
     */
    public static Tool fromItemStack(ItemStack item, Map<Modifier,Integer> bonusModifiers) {
        if (!ToolItems.isTool(item)) {
            return null;
        }
        PersistentDataContainerView pdc = item.getPersistentDataContainer();
        // Null if the tool type was from an addon that's no longer installed
        ToolType toolType = ToolType.fromId(pdc.get(NamespacedKeys.toolType, PersistentDataType.STRING));
        if (toolType == null) {
            return null;
        }
        ToolMaterial primary = ToolMaterial.fromId(pdc.getOrDefault(NamespacedKeys.primaryMaterial, PersistentDataType.STRING, ""));
        ToolMaterial secondary = ToolMaterial.fromId(pdc.getOrDefault(NamespacedKeys.secondaryMaterial, PersistentDataType.STRING, ""));
        ToolMaterial tertiary = ToolMaterial.fromId(pdc.getOrDefault(NamespacedKeys.tertiaryMaterial, PersistentDataType.STRING, ""));
        if (primary == null || secondary == null || tertiary == null) {
            return null;
        }
        if (bonusModifiers == null) {
            bonusModifiers = plugin.getModifierManager().getBonusModifiers(item);
        }
        return new Tool(toolType, primary, secondary, tertiary, bonusModifiers);
    }

    /***
     * Copies what players can change about a tool (damage, enchantments, name, anvil repair cost) from an older copy
     * of the tool onto this one, e.g. after rebuilding it.
     */
    public void copyPlayerChanges(ItemStack oldItem) {
        int maxDamage = item.getDataOrDefault(DataComponentTypes.MAX_DAMAGE, 1);
        // Keep the tool from breaking if its new max durability is lower than the damage it had
        item.setData(DataComponentTypes.DAMAGE, Math.min(oldItem.getDataOrDefault(DataComponentTypes.DAMAGE, 0), maxDamage - 1));
        item.addUnsafeEnchantments(oldItem.getEnchantments());
        if (oldItem.hasData(DataComponentTypes.CUSTOM_NAME)) {
            item.setData(DataComponentTypes.CUSTOM_NAME, oldItem.getData(DataComponentTypes.CUSTOM_NAME));
        }
        if (oldItem.hasData(DataComponentTypes.REPAIR_COST)) {
            item.setData(DataComponentTypes.REPAIR_COST, oldItem.getData(DataComponentTypes.REPAIR_COST));
        }
    }
}
