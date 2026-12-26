package us.to.midensthings.dynamicTools.api;

import org.bukkit.inventory.ItemStack;
import us.to.midensthings.dynamicTools.tools.ToolItems;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/***
 * Decides which vanilla items can't be crafted (in crafting tables, crafters and smithing table upgrades), so players
 * make DynamicTools versions instead. DynamicTools blocks vanilla tools when block-vanilla-tools is on in config.yml,
 * and addons can block their own, e.g. DTArmorAddon blocks vanilla armor:
 * <pre>
 * plugin.getVanillaItemBlocker().block(item -&gt; config.getBoolean("block-vanilla-armor") &amp;&amp; isArmor(item));
 * </pre>
 * DynamicTools items are never blocked. The check runs every time a recipe's result is shown, so keep it fast.
 */
public class VanillaItemBlocker {
    private final List<Predicate<ItemStack>> blocks = new CopyOnWriteArrayList<>();

    /***
     * Blocks crafting the vanilla items that match the check. Read config options inside the check, rather than once
     * when registering it, so /dt reload changes them.
     */
    public void block(Predicate<ItemStack> check) {
        blocks.add(check);
    }

    /***
     * @return true if crafting this vanilla item is blocked. Always false for DynamicTools items, even ones built on a
     * blocked vanilla item (e.g. DTArmorAddon's iron helmets), so the checks don't need to look for them.
     */
    public boolean isBlocked(ItemStack item) {
        if (item == null || item.isEmpty() || ToolItems.isDynamicToolsItem(item)) {
            return false;
        }
        for (Predicate<ItemStack> check : blocks) {
            if (check.test(item)) {
                return true;
            }
        }
        return false;
    }
}
