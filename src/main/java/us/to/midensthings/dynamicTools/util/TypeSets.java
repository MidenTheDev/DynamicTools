package us.to.midensthings.dynamicTools.util;

import us.to.midensthings.dynamicTools.tools.ToolType;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/***
 * Common sets of tool types for Modifier.getValidToolTypes. They always reflect the registered tool types,
 * so tool types added by addons are included, e.g. an addon's hammer is in onlyTools if it's a mining tool.
 */
public class TypeSets {

    /***
     * Mining tools: the pickaxe, axe, shovel and hoe, and any other tool type with the "mining" tag
     */
    public static final Set<ToolType> onlyTools = withTag(ToolType.TAG_MINING);
    /***
     * Melee weapons: the axe, sword, mace and spear, and any other tool type with the "weapon" tag
     */
    public static final Set<ToolType> onlyWeapons = withTag(ToolType.TAG_WEAPON);
    /***
     * Mining tools and melee weapons, which are the tool types made in tiers like vanilla tools (wooden, stone, iron, diamond)
     */
    public static final Set<ToolType> toolsAndWeapons = withAnyTag(ToolType.TAG_MINING, ToolType.TAG_WEAPON);
    /***
     * Every tool type
     */
    public static final Set<ToolType> all = new LiveSet(toolType -> true);

    /***
     * @deprecated armor is in DTArmorAddon now, use withTag("armor")
     */
    @Deprecated(since = "1.1.0")
    public static final Set<ToolType> onlyArmor = withTag("armor");
    /***
     * @deprecated armor is in DTArmorAddon now, use withoutTag("armor")
     */
    @Deprecated(since = "1.1.0")
    public static final Set<ToolType> noArmor = withoutTag("armor");

    /***
     * @return the tool types with the tag, e.g. "ranged" for an addon's bows. The set updates as tool types are registered.
     */
    public static Set<ToolType> withTag(String tag) {
        String lowercase = tag.toLowerCase(Locale.ROOT);
        return new LiveSet(toolType -> toolType.hasTag(lowercase));
    }

    /***
     * @return the tool types with at least one of the tags
     */
    public static Set<ToolType> withAnyTag(String... tags) {
        List<String> lowercase = List.of(tags).stream().map(tag -> tag.toLowerCase(Locale.ROOT)).toList();
        return new LiveSet(toolType -> lowercase.stream().anyMatch(toolType::hasTag));
    }

    /***
     * @return the tool types without the tag
     */
    public static Set<ToolType> withoutTag(String tag) {
        String lowercase = tag.toLowerCase(Locale.ROOT);
        return new LiveSet(toolType -> !toolType.hasTag(lowercase));
    }

    /***
     * @return the tool types that match a filter, e.g. matching(type -&gt; type.hasStat(MyAddon.ARROW_DAMAGE))
     */
    public static Set<ToolType> matching(Predicate<ToolType> filter) {
        return new LiveSet(filter);
    }

    /***
     * A read-only set of the registered tool types that match a filter.
     */
    private static final class LiveSet extends AbstractSet<ToolType> {
        private final Predicate<ToolType> filter;

        private LiveSet(Predicate<ToolType> filter) {
            this.filter = filter;
        }

        @Override
        public boolean contains(Object o) {
            return o instanceof ToolType toolType && filter.test(toolType) && ToolType.fromId(toolType.getId()) == toolType;
        }

        @Override
        public Iterator<ToolType> iterator() {
            return ToolType.values().stream().filter(filter).iterator();
        }

        @Override
        public int size() {
            return (int) ToolType.values().stream().filter(filter).count();
        }
    }
}
