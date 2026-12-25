package us.to.midensthings.dynamicTools.util;

import us.to.midensthings.dynamicTools.tools.ToolType;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Predicate;

/***
 * Common sets of tool types for Modifier.getValidToolTypes. They always reflect the registered tool types,
 * so tool types added by addons are included, e.g. an addon's hammer is in onlyTools if it's a mining tool.
 */
public class TypeSets {

    /***
     * Mining tools: the pickaxe, axe, shovel and hoe, and any other tool type that's a mining tool
     */
    public static final Set<ToolType> onlyTools = new LiveSet(ToolType::isMiningTool);
    /***
     * Weapons: the axe, sword, mace and spear, and any other tool type that's a weapon
     */
    public static final Set<ToolType> onlyWeapons = new LiveSet(ToolType::isWeapon);
    /***
     * Armor: the helmet, chestplate, leggings and boots, and any other tool type that's armor
     */
    public static final Set<ToolType> onlyArmor = new LiveSet(ToolType::isArmor);
    /***
     * Every tool type except armor
     */
    public static final Set<ToolType> noArmor = new LiveSet(toolType -> !toolType.isArmor());
    /***
     * Every tool type
     */
    public static final Set<ToolType> all = new LiveSet(toolType -> true);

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
