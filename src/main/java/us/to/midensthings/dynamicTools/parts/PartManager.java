package us.to.midensthings.dynamicTools.parts;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.compat.CraftEngineCompat;
import us.to.midensthings.dynamicTools.compat.ItemsAdderCompat;
import us.to.midensthings.dynamicTools.resourcepack.ResourcePackGenerator;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;
import us.to.midensthings.dynamicTools.util.NamespacedKeys;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class PartManager {
    private final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);
    // Part types whose missing custom item has been warned about, so the warning is only logged once each
    private final Set<PartType> warnedMissing = ConcurrentHashMap.newKeySet();

    /***
     * Creates a new part item from the custom item source plugin, tagged with the part type and material.
     * If the custom item plugin doesn't have the part's item loaded (e.g. an addon's part on the first start after
     * installing it), the part is made from paper with the part type's item model instead.
     * @return the part item
     */
    public ItemStack getNewPartStack(PartType partType, ToolMaterial toolMaterial) {
        ItemStack item;
        switch (plugin.getCustomItemSource()) {
            case ITEMSADDER:
                ItemsAdderCompat iaComp = new ItemsAdderCompat();
                item = iaComp.getPartStack(partType);
                break;
            default:
                // default to CraftEngine
                CraftEngineCompat ceComp = new CraftEngineCompat();
                item = ceComp.getPartStack(partType);

        }
        if (item == null) {
            if (warnedMissing.add(partType)) {
                plugin.getLogger().warning("Could not find the custom item for part " + partType.getId() + ". Make sure the DynamicTools configs are loaded in "
                        + plugin.getCustomItemSourceName() + ". Using a plain item for it until then.");
            }
            item = ItemStack.of(Material.PAPER);
            item.setData(DataComponentTypes.ITEM_MODEL, partType.getItemModel());
        }

        // Set name
        String nameString = toolMaterial.getDisplayName()+" "+partType.getDisplayName();
        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize(nameString)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));

        // Use the material's texture instead of the custom item plugin's model
        ResourcePackGenerator.applyPartModel(item, partType, toolMaterial);

        // Set PDC data
        item.editPersistentDataContainer(pdc -> {
            pdc.set(NamespacedKeys.partType, PersistentDataType.STRING,partType.name());
            pdc.set(NamespacedKeys.partMaterial, PersistentDataType.STRING,toolMaterial.getId());
            // The material's custom-data, which tools made with the part also get
            toolMaterial.getCustomData().forEach(data -> data.apply(pdc));
        });

        return item;
    }
}
