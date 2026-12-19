package us.to.midensthings.dynamicTools.api.events;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;

/***
 * Called when a player tries to craft a part by taking it out of the Part Crafter, before the part is given to them
 * and before the material is used up. Cancelling it stops the craft: the player gets nothing and keeps their material.
 * <p>
 * Called on the player's thread (the main thread, or the player's region thread on Folia).
 */
public class PartCraftEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final PartType partType;
    private final ToolMaterial material;
    private final int materialCost;
    private ItemStack result;
    private boolean cancelled;

    public PartCraftEvent(@NotNull Player player, @NotNull PartType partType, @NotNull ToolMaterial material,
                          int materialCost, @NotNull ItemStack result) {
        super(player);
        this.partType = partType;
        this.material = material;
        this.materialCost = materialCost;
        this.result = result;
    }

    /***
     * @return the type of part being crafted, e.g. a pickaxe head
     */
    public @NotNull PartType getPartType() {
        return partType;
    }

    /***
     * @return the material the part is made of
     */
    public @NotNull ToolMaterial getMaterial() {
        return material;
    }

    /***
     * @return how many of the input items the part uses up
     */
    public int getMaterialCost() {
        return materialCost;
    }

    /***
     * @return a copy of the part the player will get. Change it with {@link #setResult(ItemStack)}.
     */
    public @NotNull ItemStack getResult() {
        return result.clone();
    }

    /***
     * Changes the item the player gets. The material is used up the same as for the normal part.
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
