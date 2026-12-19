package us.to.midensthings.dynamicTools.api.events;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import us.to.midensthings.dynamicTools.tools.Tool;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;
import us.to.midensthings.dynamicTools.tools.ToolType;

/***
 * Called when a player tries to craft a tool or armor piece by taking it out of the Part Assembler, before it's given
 * to them and before the parts are used up. Cancelling it stops the craft: the player gets nothing and keeps their parts.
 * <p>
 * Called on the player's thread (the main thread, or the player's region thread on Folia).
 */
public class ToolCraftEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Tool tool;
    private ItemStack result;
    private boolean cancelled;

    public ToolCraftEvent(@NotNull Player player, @NotNull Tool tool, @NotNull ItemStack result) {
        super(player);
        this.tool = tool;
        this.result = result;
    }

    /***
     * @return the tool being crafted, with its stats and modifiers
     */
    public @NotNull Tool getTool() {
        return tool;
    }

    /***
     * @return the type of tool being crafted, e.g. a pickaxe or a helmet
     */
    public @NotNull ToolType getToolType() {
        return tool.getToolType();
    }

    /***
     * @return the material of the head (or the armor's main part), which counts fully towards the stats
     */
    public @NotNull ToolMaterial getPrimaryMaterial() {
        return tool.getPrimaryMaterial();
    }

    /***
     * @return the material of the second part, which counts for half
     */
    public @NotNull ToolMaterial getSecondaryMaterial() {
        return tool.getSecondaryMaterial();
    }

    /***
     * @return the material of the third part, which counts for half
     */
    public @NotNull ToolMaterial getTertiaryMaterial() {
        return tool.getTertiaryMaterial();
    }

    /***
     * @return a copy of the item the player will get. Change it with {@link #setResult(ItemStack)}.
     */
    public @NotNull ItemStack getResult() {
        return result.clone();
    }

    /***
     * Changes the item the player gets. The parts are used up the same as for the normal tool.
     * @param result the item to give, which can't be empty. Cancel the event to give nothing.
     */
    public void setResult(@NotNull ItemStack result) {
        if (result == null || result.isEmpty()) {
            throw new IllegalArgumentException("The result can't be empty, cancel the event instead");
        }
        this.result = result.clone();
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
