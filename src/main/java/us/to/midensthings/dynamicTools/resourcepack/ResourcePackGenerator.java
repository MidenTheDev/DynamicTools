package us.to.midensthings.dynamicTools.resourcepack;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import org.bukkit.inventory.ItemStack;
import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.modifiers.PartSlot;
import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;
import us.to.midensthings.dynamicTools.tools.ToolType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/***
 * Generates the textures, models and item model definitions for parts and tools into assets/dynamictools.
 * <pre>
 * textures/item/part/&lt;material&gt;/&lt;part&gt;.png                   part icons (PartType.getTexture) recolored with the material's colors
 * models/item/part/&lt;material&gt;/&lt;part&gt;.json                     one model per part of each material
 * textures/item/&lt;model path&gt;/&lt;material&gt;/&lt;layer&gt;.png          tool layers (ToolType.getLayers) recolored the same way,
 *                                                                 e.g. textures/item/tool/pickaxe/iron/head.png
 * models/item/&lt;model path&gt;/&lt;primary&gt;/&lt;secondary&gt;/&lt;tertiary&gt;.json  the layers stacked into a finished tool
 * textures|models/item/&lt;model path&gt;.&lt;state&gt;/...                the same for each model state, e.g. a bow being pulled
 * items/part/&lt;part&gt;, items/&lt;model path&gt;                         pick the model from the item's custom_model_data string
 * textures/entity/equipment/&lt;layer type&gt;/&lt;equipment&gt;/&lt;material&gt;/&lt;slot&gt;.png  worn layers (EquipmentModel) recolored
 * equipment/&lt;equipment&gt;/&lt;primary&gt;/&lt;secondary&gt;/&lt;tertiary&gt;.json   the worn layers stacked
 * </pre>
 * Parts and tools of materials without colors use the uncolored textures in the base folders.
 * Tool types without all three layers aren't generated and keep their vanilla look.
 */
public class ResourcePackGenerator {
    private static final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);

    public static final String NAMESPACE = "dynamictools";
    /***
     * The name of a tool's normal model in an ItemModelTemplate's models
     */
    public static final String DEFAULT_STATE = "default";

    // Everything in these folders is generated, so files in them that aren't generated any more get deleted.
    // The folders of each tool type's model path are added to these. tool and armor are always cleaned up, so the files
    // of an addon that was removed (like armor from DTArmorAddon, or armor from before it moved there) don't stay behind.
    private static final List<String> GENERATED_FOLDERS = List.of(
            "textures/item/part", "models/item/part", "items/part",
            "textures/item/tool", "models/item/tool", "items/tool",
            "textures/item/armor", "models/item/armor", "items/armor",
            "equipment", "textures/entity/equipment");

    private static final Gson GSON = new Gson();

    // Path relative to assets/dynamictools -> file contents
    private final Map<String, byte[]> files = new TreeMap<>();

    /***
     * Generates every file from the registered materials and writes the ones that changed.
     * @param assetsFolder the assets/dynamictools folder of the resource pack
     * @return the number of files written or deleted
     */
    public int generate(Path assetsFolder) throws IOException {
        return generate(assetsFolder, plugin.getToolMaterialRegistry().getMaterials(), false);
    }

    /***
     * Generates every file and writes them. Safe to run off the main thread, as long as the materials list is a copy.
     * @param assetsFolder the assets/dynamictools folder of the resource pack
     * @param toolMaterials the materials to generate textures for
     * @param force write every file, even the ones that haven't changed
     * @return the number of files written or deleted
     */
    public int generate(Path assetsFolder, Collection<ToolMaterial> toolMaterials, boolean force) throws IOException {
        files.clear();

        List<ToolMaterial> materials = new ArrayList<>();
        for (ToolMaterial material : toolMaterials) {
            if (material.getColors() == null) {
                continue;
            }
            if (!hasValidId(material)) {
                plugin.getLogger().warning("Material " + material.getId() + " can't have textures, its ID can only use lowercase letters, numbers, _ - and . and can't be \"base\"");
                continue;
            }
            materials.add(material);
        }
        materials.sort(Comparator.comparing(ToolMaterial::getId));

        for (PartType partType : PartType.values()) {
            if (hasTexture(partType)) {
                generatePart(partType, partType.getTexture(), materials);
            }
        }
        Set<String> generatedFolders = new LinkedHashSet<>(GENERATED_FOLDERS);
        // Tool types sharing an equipment model share its assets
        Map<EquipmentModel, List<ToolType>> equipment = new LinkedHashMap<>();
        for (ToolType toolType : ToolType.values()) {
            if (hasTextures(toolType)) {
                generateTool(toolType, materials);
                String topFolder = toolType.getModelPath().split("/")[0];
                generatedFolders.addAll(List.of("textures/item/" + topFolder, "models/item/" + topFolder, "items/" + topFolder));
            }
            if (hasEquipmentTextures(toolType)) {
                equipment.computeIfAbsent(toolType.getEquipmentModel(), model -> new ArrayList<>()).add(toolType);
            }
        }
        for (Map.Entry<EquipmentModel, List<ToolType>> entry : equipment.entrySet()) {
            generateEquipment(entry.getKey(), entry.getValue(), materials);
        }

        return write(assetsFolder, generatedFolders, force);
    }

    private void generatePart(PartType partType, BufferedImage baseTexture, List<ToolMaterial> materials) throws IOException {
        String part = partType.getId();
        String texture = partType.getId();

        addTexture("part/base/" + texture, baseTexture);
        String baseModel = addModel("part/base/" + part, "minecraft:item/generated", "part/base/" + texture);

        JsonArray cases = new JsonArray();
        for (ToolMaterial material : materials) {
            if (!material.getValidParts().contains(partType)) {
                continue;
            }
            String texturePath = "part/" + material.getId() + "/" + texture;
            float[] range = TextureRecolorer.luminanceRange(baseTexture);
            addTexture(texturePath, TextureRecolorer.recolor(baseTexture, material.getColors(), range[0], range[1], partType.getColorRange()));
            String model = addModel("part/" + material.getId() + "/" + part, "minecraft:item/generated", texturePath);
            cases.add(selectCase(material.getId(), modelReference(model)));
        }
        addItemDefinition("part/" + part, cases, modelReference(baseModel));
    }

    private void generateTool(ToolType toolType, List<ToolMaterial> materials) throws IOException {
        String path = toolType.getModelPath();
        String[] layerNames = getLayerNames(toolType);
        List<PartType> parts = toolType.getParts();

        // The default model and every model state, each with its own layers
        Map<String, ToolType.Layers> states = new LinkedHashMap<>();
        states.put(DEFAULT_STATE, toolType.getLayers());
        states.putAll(toolType.getModelStates());

        // Recolor each layer of each state for every material that can make that part. A state's layer that's the same
        // image as the default layer reuses its textures. A primary layer that's the part's icon was already recolored by generatePart.
        for (Map.Entry<String, ToolType.Layers> state : states.entrySet()) {
            ToolType.Layers layers = state.getValue();
            BufferedImage[] images = {layers.primary(), layers.secondary(), layers.tertiary()};
            // Each layer is stretched over the material's colors, unless the tool type shares one brightness range across its layers
            float[] sharedRange = toolType.hasSharedBrightness() ? TextureRecolorer.luminanceRange(images) : null;
            for (int i = 0; i < 3; i++) {
                if (!ownsLayer(toolType, state.getKey(), i)) {
                    continue;
                }
                String folder = statePath(path, state.getKey());
                float[] range = sharedRange != null ? sharedRange : TextureRecolorer.luminanceRange(images[i]);
                addTexture(folder + "/base/" + layerNames[i], images[i]);
                for (ToolMaterial material : materialsFor(materials, parts.get(i))) {
                    addTexture(folder + "/" + material.getId() + "/" + layerNames[i], TextureRecolorer.recolor(images[i], material.getColors(),
                            range[0], range[1], TextureRecolorer.ColorRange.FULL));
                }
            }
        }

        // States with an overlay draw it on top of everything, as it is
        Map<String, String> overlays = new LinkedHashMap<>();
        for (String state : states.keySet()) {
            BufferedImage overlay = toolType.getModelStateOverlay(state);
            if (overlay != null) {
                addTexture(statePath(path, state) + "/overlay", overlay);
                overlays.put(state, statePath(path, state) + "/overlay");
            }
        }

        // The secondary part (handle) is drawn at the back, then the primary part (head), then the tertiary part (binding) on top
        Map<String, JsonObject> baseModels = new LinkedHashMap<>();
        for (String state : states.keySet()) {
            String model = addModel(statePath(path, state) + "/base", toolType.getItemModelParent(), withOverlay(overlays.get(state),
                    layerTexture(toolType, state, 1, "base"), layerTexture(toolType, state, 0, "base"), layerTexture(toolType, state, 2, "base")));
            baseModels.put(state, modelReference(model));
        }

        JsonArray cases = new JsonArray();
        for (ToolMaterial primary : materialsFor(materials, parts.get(0))) {
            for (ToolMaterial secondary : materialsFor(materials, parts.get(1))) {
                for (ToolMaterial tertiary : materialsFor(materials, parts.get(2))) {
                    String combination = getModelData(primary, secondary, tertiary);
                    Map<String, JsonObject> models = new LinkedHashMap<>();
                    for (String state : states.keySet()) {
                        String model = addModel(statePath(path, state) + "/" + combination, toolType.getItemModelParent(), withOverlay(overlays.get(state),
                                layerTexture(toolType, state, 1, secondary.getId()),
                                layerTexture(toolType, state, 0, primary.getId()),
                                layerTexture(toolType, state, 2, tertiary.getId())));
                        models.put(state, modelReference(model));
                    }
                    cases.add(selectCase(combination, toolType.getItemModelTemplate().build(models)));
                }
            }
        }
        addItemDefinition(path, cases, toolType.getItemModelTemplate().build(baseModels));
    }

    /***
     * @return the textures with the overlay added on top, if there is one
     */
    private static String[] withOverlay(String overlay, String... textures) {
        if (overlay == null) {
            return textures;
        }
        String[] withOverlay = Arrays.copyOf(textures, textures.length + 1);
        withOverlay[textures.length] = overlay;
        return withOverlay;
    }

    /***
     * @return the folder of a model state's textures and models: the model path for the default state, e.g. tool/bow,
     * and the model path and state for the others, e.g. tool/bow.pulling_0. Tool type IDs can't have dots, so these
     * can't be another tool type's folder.
     */
    private static String statePath(String modelPath, String state) {
        return state.equals(DEFAULT_STATE) ? modelPath : modelPath + "." + state;
    }

    /***
     * @return the layer at index 0-2 of a model state
     */
    private static BufferedImage layerImage(ToolType toolType, String state, int index) {
        ToolType.Layers layers = state.equals(DEFAULT_STATE) ? toolType.getLayers() : toolType.getModelStates().get(state);
        return switch (index) {
            case 0 -> layers.primary();
            case 1 -> layers.secondary();
            default -> layers.tertiary();
        };
    }

    /***
     * @return true if the state has its own textures for the layer, rather than the part's icon or the default state's layer
     */
    private static boolean ownsLayer(ToolType toolType, String state, int index) {
        if (index == 0 && toolType.isPrimaryLayerFromPartIcon()) {
            return false;
        }
        return state.equals(DEFAULT_STATE) || layerImage(toolType, state, index) != layerImage(toolType, DEFAULT_STATE, index);
    }

    /***
     * @return the texture of a layer of the tool for a material (or "base"): the part's icon for a primary layer that's
     * the part's icon, the default state's texture if the state reuses its layer, otherwise the state's own texture
     */
    private static String layerTexture(ToolType toolType, String state, int index, String material) {
        if (index == 0 && toolType.isPrimaryLayerFromPartIcon()) {
            return "part/" + material + "/" + toolType.getPrimaryPart().getId();
        }
        String owner = ownsLayer(toolType, state, index) ? state : DEFAULT_STATE;
        return statePath(toolType.getModelPath(), owner) + "/" + material + "/" + getLayerNames(toolType)[index];
    }

    /***
     * Generates the worn textures of an equipment model and one equipment asset per combination of the materials that
     * can make the parts of the tool types using it. An asset is shared by every one of those tool types made of the
     * same materials, like a helmet and a chestplate.
     */
    private void generateEquipment(EquipmentModel model, List<ToolType> toolTypes, List<ToolMaterial> materials) throws IOException {
        List<List<ToolMaterial>> slotMaterials = new ArrayList<>();
        for (PartSlot slot : PartSlot.values()) {
            List<PartType> slotParts = toolTypes.stream().map(toolType -> toolType.getParts().get(slot.ordinal())).distinct().toList();
            slotMaterials.add(materials.stream().filter(material -> slotParts.stream().anyMatch(material.getValidParts()::contains)).toList());
        }

        // Every worn layer is recolored with one brightness range across all of the textures, so each layer stays as light
        // or dark compared to the others as it's drawn, and a shade gets the same color on every layer type
        List<BufferedImage> allLayers = new ArrayList<>();
        model.getLayers().values().forEach(layers -> allLayers.addAll(List.of(layers.primary(), layers.secondary(), layers.tertiary())));
        float[] range = TextureRecolorer.luminanceRange(allLayers.toArray(BufferedImage[]::new));

        for (Map.Entry<String, ToolType.Layers> layerType : model.getLayers().entrySet()) {
            ToolType.Layers layers = layerType.getValue();
            BufferedImage[] images = {layers.primary(), layers.secondary(), layers.tertiary()};
            for (PartSlot slot : PartSlot.values()) {
                BufferedImage image = images[slot.ordinal()];
                addEquipmentTexture(layerType.getKey(), model.getId() + "/base/" + slotName(slot), image);
                for (ToolMaterial material : slotMaterials.get(slot.ordinal())) {
                    addEquipmentTexture(layerType.getKey(), model.getId() + "/" + material.getId() + "/" + slotName(slot),
                            TextureRecolorer.recolor(image, material.getColors(), range[0], range[1], model.getColorRange(slot)));
                }
            }
        }

        addEquipmentAsset(model, "base", "base", "base", "base");
        for (ToolMaterial primary : slotMaterials.get(0)) {
            for (ToolMaterial secondary : slotMaterials.get(1)) {
                for (ToolMaterial tertiary : slotMaterials.get(2)) {
                    addEquipmentAsset(model, getModelData(primary, secondary, tertiary), primary.getId(), secondary.getId(), tertiary.getId());
                }
            }
        }
    }

    private static String slotName(PartSlot slot) {
        return slot.name().toLowerCase(Locale.ROOT);
    }

    private void addEquipmentTexture(String layerType, String path, BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        files.put("textures/entity/equipment/" + layerType + "/" + path + ".png", out.toByteArray());
    }

    /***
     * Adds an equipment asset that draws the layers of each layer type in the equipment model's draw order.
     */
    private void addEquipmentAsset(EquipmentModel model, String path, String primary, String secondary, String tertiary) {
        String[] materials = {primary, secondary, tertiary};
        JsonObject layerTypes = new JsonObject();
        for (String layerType : model.getLayers().keySet()) {
            JsonArray layers = new JsonArray();
            for (PartSlot slot : model.getDrawOrder()) {
                JsonObject layer = new JsonObject();
                layer.addProperty("texture", NAMESPACE + ":" + model.getId() + "/" + materials[slot.ordinal()] + "/" + slotName(slot));
                layers.add(layer);
            }
            layerTypes.add(layerType, layers);
        }
        JsonObject asset = new JsonObject();
        asset.add("layers", layerTypes);
        files.put("equipment/" + model.getId() + "/" + path + ".json", GSON.toJson(asset).getBytes(StandardCharsets.UTF_8));
    }

    private static List<ToolMaterial> materialsFor(List<ToolMaterial> materials, PartType partType) {
        return materials.stream().filter(material -> material.getValidParts().contains(partType)).toList();
    }

    private void addTexture(String path, BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        files.put("textures/item/" + path + ".png", out.toByteArray());
    }

    /***
     * Adds an item model made of texture layers, the first layer at the back.
     * @return the model's resource location
     */
    private String addModel(String path, String parent, String... textures) {
        JsonObject layers = new JsonObject();
        for (int i = 0; i < textures.length; i++) {
            layers.addProperty("layer" + i, NAMESPACE + ":item/" + textures[i]);
        }
        JsonObject model = new JsonObject();
        model.addProperty("parent", parent);
        model.add("textures", layers);
        files.put("models/item/" + path + ".json", GSON.toJson(model).getBytes(StandardCharsets.UTF_8));
        return NAMESPACE + ":item/" + path;
    }

    /***
     * Adds an item model definition that picks a model by the item's first custom_model_data string.
     */
    private void addItemDefinition(String path, JsonArray cases, JsonObject fallback) {
        JsonObject select = new JsonObject();
        select.addProperty("type", "minecraft:select");
        select.addProperty("property", "minecraft:custom_model_data");
        select.addProperty("index", 0);
        select.add("cases", cases);
        select.add("fallback", fallback);

        JsonObject definition = new JsonObject();
        definition.add("model", select);
        files.put("items/" + path + ".json", GSON.toJson(definition).getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject selectCase(String when, JsonObject model) {
        JsonObject selectCase = new JsonObject();
        selectCase.addProperty("when", when);
        selectCase.add("model", model);
        return selectCase;
    }

    private static JsonObject modelReference(String model) {
        JsonObject reference = new JsonObject();
        reference.addProperty("type", "minecraft:model");
        reference.addProperty("model", model);
        return reference;
    }

    /***
     * Writes the generated files that changed and deletes generated files from earlier runs that aren't generated any more.
     * @param generatedFolders the folders whose files that aren't generated any more get deleted
     * @param force write every file, even the ones that haven't changed
     * @return the number of files written or deleted
     */
    private int write(Path assetsFolder, Collection<String> generatedFolders, boolean force) throws IOException {
        int changed = 0;

        for (String folder : generatedFolders) {
            Path generatedFolder = assetsFolder.resolve(folder);
            if (!Files.isDirectory(generatedFolder)) {
                continue;
            }
            List<Path> existing;
            try (Stream<Path> walk = Files.walk(generatedFolder)) {
                // Deepest paths first so folders are emptied before they're checked
                existing = walk.sorted(Comparator.reverseOrder()).toList();
            }
            for (Path path : existing) {
                if (Files.isDirectory(path)) {
                    try (Stream<Path> contents = Files.list(path)) {
                        if (contents.findAny().isEmpty()) {
                            Files.delete(path);
                        }
                    }
                } else if (!files.containsKey(relativePath(assetsFolder, path))) {
                    Files.delete(path);
                    changed++;
                }
            }
        }

        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            Path target = assetsFolder.resolve(file.getKey());
            if (!force && Files.isRegularFile(target) && Arrays.equals(Files.readAllBytes(target), file.getValue())) {
                continue;
            }
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
            changed++;
        }
        return changed;
    }

    private static String relativePath(Path root, Path file) {
        return root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
    }

    /***
     * @return true if the part type has a texture to generate its part icons from
     */
    public static boolean hasTexture(PartType partType) {
        return partType.getTexture() != null;
    }

    /***
     * @return true if the tool type has all three layers to generate finished tools from
     */
    public static boolean hasTextures(ToolType toolType) {
        return toolType.getLayers() != null;
    }

    /***
     * @return true if the tool type has an equipment model with textures to generate its worn look from
     */
    public static boolean hasEquipmentTextures(ToolType toolType) {
        return toolType.getEquipmentModel() != null && !toolType.getEquipmentModel().getLayers().isEmpty();
    }

    /***
     * @return the file names of the tool type's primary, secondary and tertiary layers: its part names in lowercase
     * (e.g. head, handle and binding), or primary, secondary and tertiary if they don't make three different file names
     */
    private static String[] getLayerNames(ToolType toolType) {
        String[] names = toolType.getPartNames().stream()
                .map(name -> name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_"))
                .toArray(String[]::new);
        if (Arrays.stream(names).distinct().count() != 3 || Arrays.asList(names).contains("base") || Arrays.stream(names).anyMatch(String::isEmpty)) {
            return new String[]{"primary", "secondary", "tertiary"};
        }
        return names;
    }

    private static boolean hasValidId(ToolMaterial material) {
        return material.getId().matches("[a-z0-9_.-]+") && !material.getId().equals("base");
    }

    /***
     * @return true if textures were generated for the material as this part
     */
    private static boolean hasGeneratedTexture(ToolMaterial material, PartType partType) {
        return material.getColors() != null && hasValidId(material) && material.getValidParts().contains(partType);
    }

    private static boolean isEnabled() {
        return plugin.getConfig().getBoolean("resource-pack.generate", true);
    }

    /***
     * @return the custom_model_data string that selects a tool's model, e.g. "iron/wood/gold" for head/handle/binding
     */
    public static String getModelData(ToolMaterial head, ToolMaterial handle, ToolMaterial binding) {
        return head.getId() + "/" + handle.getId() + "/" + binding.getId();
    }

    /***
     * Points the part item at its generated model. Does nothing if the resource pack isn't generated or the part has no texture.
     */
    public static void applyPartModel(ItemStack item, PartType partType, ToolMaterial material) {
        if (!isEnabled() || !hasTexture(partType)) {
            return;
        }
        item.setData(DataComponentTypes.ITEM_MODEL, Key.key(NAMESPACE, "part/" + partType.getId()));
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addString(material.getId()).build());
    }

    /***
     * Points the tool item at its generated model, and worn tools at their generated equipment asset.
     * Does nothing if the resource pack isn't generated or the textures don't exist.
     */
    public static void applyToolModel(ItemStack item, ToolType toolType, ToolMaterial primary, ToolMaterial secondary, ToolMaterial tertiary) {
        if (!isEnabled()) {
            return;
        }
        if (hasTextures(toolType)) {
            item.setData(DataComponentTypes.ITEM_MODEL, Key.key(NAMESPACE, toolType.getModelPath()));
            item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addString(getModelData(primary, secondary, tertiary)).build());
        }
        if (hasEquipmentTextures(toolType)) {
            // Equipment assets can't fall back like item models, so use the uncolored asset if this combination wasn't generated
            boolean generated = hasGeneratedTexture(primary, toolType.getPrimaryPart())
                    && hasGeneratedTexture(secondary, toolType.getSecondaryPart())
                    && hasGeneratedTexture(tertiary, toolType.getTertiaryPart());
            String model = toolType.getEquipmentModel().getId();
            Key asset = Key.key(NAMESPACE, model + "/" + (generated ? getModelData(primary, secondary, tertiary) : "base"));
            item.setData(DataComponentTypes.EQUIPPABLE, withAsset(item.getData(DataComponentTypes.EQUIPPABLE), toolType, asset));
        }
    }

    /***
     * @return a copy of the base item's equippable component that uses the given equipment asset, or a new one for the
     * tool type's attribute slot if the base item can't be worn
     */
    private static Equippable withAsset(Equippable base, ToolType toolType, Key asset) {
        if (base == null) {
            return Equippable.equippable(toolType.getAttributeSlot().getExample()).assetId(asset).build();
        }
        // Keeps everything else from the base item, e.g. its sounds and camera overlay
        return base.toBuilder().assetId(asset).build();
    }
}
