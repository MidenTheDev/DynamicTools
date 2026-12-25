package us.to.midensthings.dynamicTools.gui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;
import us.to.midensthings.dynamicTools.util.ItemManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PartCrafter implements DynamicToolsGui {
    private static final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);

    // Stonecutter-like GUI
    // Put material in left slot, possible parts show up in the right-hand slots.
    // Only show valid parts that are in the parts list.

    // The parts are shown in columns 4-8. The GUI has 3 rows, or 5 if there are more part types than 3 rows fit,
    // so the input slot stays in the middle row. If 5 rows aren't enough either, the parts scroll a row at a time.
    private static final int OUTPUT_COLUMNS = 5;
    private static final int FIRST_OUTPUT_COLUMN = 4;
    private static final int SMALL_ROWS = 3;
    private static final int LARGE_ROWS = 5;

    private final Inventory inv;
    private final WorkstationOptions options;
    private final boolean fillSlots;
    private final ItemStack slotFillMaterial;
    private final ItemStack pointerMaterial;
    private final String scrollUpMaterial;
    private final String scrollDownMaterial;
    String inventoryDisplayName;

    private final Player p;

    private final int rows;
    private final int inputSlot;
    private final int pointerSlot;
    // Above and below the pointer, next to the top and bottom rows of parts
    private final int scrollUpSlot;
    private final int scrollDownSlot;
    private final int[] outputSlots;
    private final Map<Integer, PartType> outputParts = new HashMap<>();

    // How many rows of parts are scrolled past
    private int scrollRow;
    // The material the parts are shown for, to go back to the top when it changes
    private ToolMaterial shownMaterial;

    /***
     * Opens a Part Crafter that can make every part from every material.
     */
    public PartCrafter(Player player) {
        this(player, WorkstationOptions.ALL);
    }

    /***
     * @param options the parts and materials it accepts, and its title
     */
    public PartCrafter(Player player, WorkstationOptions options) {
        p = player;
        this.options = options;

        FileConfiguration config = plugin.getConfig();
        inventoryDisplayName = options.getTitle() != null ? options.getTitle() : config.getString("part-crafter.gui.title", "Part Crafter");
        fillSlots = config.getBoolean("part-crafter.gui.fill-empty-slots", true);
        slotFillMaterial = GuiItems.createDecoration(config.getString("part-crafter.gui.fill-material"), Material.GRAY_STAINED_GLASS_PANE);
        pointerMaterial = GuiItems.createDecoration(config.getString("part-crafter.gui.pointer-material"), Material.ARROW);
        scrollUpMaterial = config.getString("part-crafter.gui.scroll-up-material", "SPECTRAL_ARROW");
        scrollDownMaterial = config.getString("part-crafter.gui.scroll-down-material", "SPECTRAL_ARROW");

        rows = chooseRows(options.getAllowedPartTypes().size(), config.getInt("part-crafter.gui.max-rows", LARGE_ROWS));
        int middleRow = rows / 2;
        inputSlot = middleRow * 9 + 1;
        pointerSlot = middleRow * 9 + FIRST_OUTPUT_COLUMN - 1;
        scrollUpSlot = FIRST_OUTPUT_COLUMN - 1;
        scrollDownSlot = (rows - 1) * 9 + FIRST_OUTPUT_COLUMN - 1;
        outputSlots = new int[rows * OUTPUT_COLUMNS];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < OUTPUT_COLUMNS; column++) {
                outputSlots[row * OUTPUT_COLUMNS + column] = row * 9 + FIRST_OUTPUT_COLUMN + column;
            }
        }

        this.inv = Bukkit.createInventory(this, rows * 9, MiniMessage.miniMessage().deserialize(inventoryDisplayName));

        if (fillSlots) {
            for (int slot = 0; slot < inv.getSize(); slot++) {
                if (slot != inputSlot) {
                    inv.setItem(slot, slotFillMaterial);
                }
            }
        }
        inv.setItem(pointerSlot, pointerMaterial);
    }

    /***
     * @return 3 rows if every part type fits in them, otherwise 5. Always odd so the input slot has a middle row.
     * @param maxRows max-rows from config.yml: 3 to always scroll past 15 part types, 5 to grow first
     */
    static int chooseRows(int partTypes, int maxRows) {
        if (maxRows < LARGE_ROWS || partTypes <= SMALL_ROWS * OUTPUT_COLUMNS) {
            return SMALL_ROWS;
        }
        return LARGE_ROWS;
    }

    @Override
    public boolean isInputSlot(int slot) {
        return slot == inputSlot;
    }

    @Override
    public void update() {
        outputParts.clear();
        for (int slot : outputSlots) {
            inv.setItem(slot, filler());
        }
        inv.setItem(scrollUpSlot, filler());
        inv.setItem(scrollDownSlot, filler());

        ItemStack input = inv.getItem(inputSlot);
        ToolMaterial material = getInputMaterial();
        if (material == null || shownMaterial == null || !material.getId().equals(shownMaterial.getId())) {
            scrollRow = 0;
        }
        shownMaterial = material;
        if (material == null) {
            return;
        }

        List<PartType> parts = getCraftableParts(material);
        int maxScroll = getMaxScroll(parts.size());
        scrollRow = Math.clamp(scrollRow, 0, maxScroll);

        int first = scrollRow * OUTPUT_COLUMNS;
        for (int index = 0; index < outputSlots.length && first + index < parts.size(); index++) {
            PartType partType = parts.get(first + index);
            ItemStack preview = plugin.getPartManager().getNewPartStack(partType, material);
            if (preview == null) {
                continue;
            }
            int cost = material.getMaterialCost(partType);
            addCostLore(preview, cost, input.getAmount() >= cost);
            inv.setItem(outputSlots[index], preview);
            outputParts.put(outputSlots[index], partType);
        }

        if (maxScroll > 0) {
            int last = Math.min(first + outputSlots.length, parts.size());
            if (scrollRow > 0) {
                inv.setItem(scrollUpSlot, scrollButton(scrollUpMaterial, "▲ Scroll Up", first, last, parts.size()));
            }
            if (scrollRow < maxScroll) {
                inv.setItem(scrollDownSlot, scrollButton(scrollDownMaterial, "▼ Scroll Down", first, last, parts.size()));
            }
        }
    }

    private ItemStack filler() {
        return fillSlots ? slotFillMaterial : null;
    }

    private ItemStack scrollButton(String material, String name, int first, int last, int total) {
        return GuiItems.createButton(material, Material.SPECTRAL_ARROW, Component.text(name, NamedTextColor.WHITE),
                List.of(Component.text("Showing parts " + (first + 1) + "-" + last + " of " + total, NamedTextColor.GRAY)));
    }

    /***
     * @return the parts this Part Crafter can make from the material, in the order it shows them
     */
    private List<PartType> getCraftableParts(ToolMaterial material) {
        return material.getValidParts().stream().filter(options::allows).toList();
    }

    /***
     * @return how many rows of parts can be scrolled past to see the last ones
     */
    private int getMaxScroll(int partCount) {
        int partRows = (partCount + OUTPUT_COLUMNS - 1) / OUTPUT_COLUMNS;
        return Math.max(0, partRows - rows);
    }

    /***
     * Scrolls the parts if the slot is a scroll button.
     * @return true if the slot was a scroll button
     */
    public boolean clickButton(int slot) {
        if (slot != scrollUpSlot && slot != scrollDownSlot) {
            return false;
        }
        ToolMaterial material = getInputMaterial();
        if (material == null) {
            return true;
        }
        int maxScroll = getMaxScroll(getCraftableParts(material).size());
        int newScroll = Math.clamp(scrollRow + (slot == scrollUpSlot ? -1 : 1), 0, maxScroll);
        if (newScroll != scrollRow) {
            scrollRow = newScroll;
            update();
        }
        return true;
    }

    private void addCostLore(ItemStack preview, int cost, boolean canAfford) {
        ItemLore existing = preview.getData(DataComponentTypes.LORE);
        List<Component> lines = existing == null ? new ArrayList<>() : new ArrayList<>(existing.lines());
        lines.add(Component.text("Cost: " + cost + " material" + (cost == 1 ? "" : "s"), canAfford ? NamedTextColor.GRAY : NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false));
        preview.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
    }

    /***
     * @return the part type shown in an output slot, or null if the slot doesn't show a part.
     */
    public PartType getPartAt(int slot) {
        return outputParts.get(slot);
    }

    /***
     * Creates the part from the current input without using up the input. Call consumeInput once the part has been given to the player.
     * @return the new part, or null if the input can't make this part here or there isn't enough of it.
     */
    public ItemStack createPart(PartType partType) {
        ItemStack input = inv.getItem(inputSlot);
        ToolMaterial material = getInputMaterial();
        if (material == null || !options.allows(partType) || !material.getValidParts().contains(partType)
                || input.getAmount() < material.getMaterialCost(partType)) {
            return null;
        }
        return plugin.getPartManager().getNewPartStack(partType, material);
    }

    /***
     * @return the material of the item in the input slot, or null if it isn't a material this Part Crafter accepts
     */
    public ToolMaterial getInputMaterial() {
        ToolMaterial material = ToolMaterial.fromItemStack(inv.getItem(inputSlot));
        return material != null && options.allows(material) ? material : null;
    }

    /***
     * Uses up the input for a part, using the input material's cost for it.
     */
    public void consumeInput(PartType partType) {
        ToolMaterial material = ToolMaterial.fromItemStack(inv.getItem(inputSlot));
        int cost = material == null ? partType.getMaterialCost() : material.getMaterialCost(partType);
        GuiItems.subtract(inv, inputSlot, cost);
    }

    @Override
    public ItemStack insertFromPlayer(ItemStack item) {
        ToolMaterial material = ToolMaterial.fromItemStack(item);
        if (material == null || !options.allows(material)) {
            return item;
        }
        return GuiItems.insert(inv, inputSlot, item);
    }

    @Override
    public void returnInputs(Player player) {
        ItemStack item = inv.getItem(inputSlot);
        if (item != null && !item.isEmpty()) {
            inv.setItem(inputSlot, null);
            ItemManager.addOrDropItem(item, player);
        }
        update();
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    /***
     * @return the parts and materials this Part Crafter accepts
     */
    public WorkstationOptions getOptions() {
        return options;
    }

    public boolean doFillSlots() {
        return fillSlots;
    }

    public ItemStack getSlotFillMaterial() {
        return slotFillMaterial;
    }

    public Player getPlayer() {
        return p;
    }

    public int getRows() {
        return rows;
    }

    public int getInputSlot() {
        return inputSlot;
    }

    public int getPointerSlot() {
        return pointerSlot;
    }

    public int getScrollUpSlot() {
        return scrollUpSlot;
    }

    public int getScrollDownSlot() {
        return scrollDownSlot;
    }

    public int[] getOutputSlots() {
        return outputSlots;
    }
}
