package us.to.midensthings.dynamicTools;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.entity.Player;
import us.to.midensthings.dynamicTools.addons.AddonLoader;
import us.to.midensthings.dynamicTools.addons.AddonResources;
import us.to.midensthings.dynamicTools.addons.DynamicToolsAddon;
import us.to.midensthings.dynamicTools.api.VanillaItemBlocker;
import us.to.midensthings.dynamicTools.util.PluginData;
import us.to.midensthings.dynamicTools.util.AdminNotifications;
import us.to.midensthings.dynamicTools.util.UpdateTracker;
import us.to.midensthings.dynamicTools.gui.DynamicToolsGui;
import us.to.midensthings.dynamicTools.commands.CoreCommands;
import us.to.midensthings.dynamicTools.commands.DebugCommands;
import us.to.midensthings.dynamicTools.compat.CraftEngineCompat;
import us.to.midensthings.dynamicTools.compat.CraftEngineStartupReload;
import us.to.midensthings.dynamicTools.compat.ItemsAdderBlockRecipes;
import us.to.midensthings.dynamicTools.compat.ItemsAdderCompat;
import us.to.midensthings.dynamicTools.events.GuiListener;
import us.to.midensthings.dynamicTools.events.VanillaRecipeListener;
import us.to.midensthings.dynamicTools.events.WorkstationListener;
import us.to.midensthings.dynamicTools.modifiers.Modifier;
import us.to.midensthings.dynamicTools.modifiers.ModifierManager;
import us.to.midensthings.dynamicTools.modifiers.ModifierRegistry;
import us.to.midensthings.dynamicTools.modifiers.builtin.*;
import us.to.midensthings.dynamicTools.parts.PartType;
import us.to.midensthings.dynamicTools.parts.PartTypeRegistry;
import us.to.midensthings.dynamicTools.gui.WorkstationRegistry;
import us.to.midensthings.dynamicTools.resourcepack.ResourcePackGenerator;
import us.to.midensthings.dynamicTools.tools.CustomAttribute;
import us.to.midensthings.dynamicTools.tools.CustomItemData;
import us.to.midensthings.dynamicTools.tools.MaterialColors;
import us.to.midensthings.dynamicTools.tools.ToolMaterial;
import us.to.midensthings.dynamicTools.tools.Stat;
import us.to.midensthings.dynamicTools.tools.StatRegistry;
import us.to.midensthings.dynamicTools.tools.ToolMaterialRegistry;
import us.to.midensthings.dynamicTools.tools.ToolType;
import us.to.midensthings.dynamicTools.tools.ToolTypeRegistry;
import net.kyori.adventure.text.minimessage.MiniMessage;
import us.to.midensthings.dynamicTools.parts.PartManager;
import net.kyori.adventure.text.format.TextColor;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public final class DynamicTools extends JavaPlugin {
    public enum CustomItemSource {
        ITEMSADDER,
        CRAFTENGINE
    }
    
    // volatile because /dt reload replaces these while other region threads may be reading them on Folia
    private volatile ToolMaterialRegistry toolMaterialRegistry;
    // The attributes from custom-attributes.yml, by ID
    private volatile Map<String, CustomAttribute> customAttributes = Map.of();
    File customAttributesFile = new File(this.getDataFolder()+"/custom-attributes.yml");
    private PartManager partManager;
    private StatRegistry statRegistry;
    private PartTypeRegistry partTypeRegistry;
    private ToolTypeRegistry toolTypeRegistry;
    private WorkstationRegistry workstationRegistry;
    private ModifierRegistry modifierRegistry;
    private ModifierManager modifierManager;
    private AddonLoader addonLoader;
    private UpdateTracker updateTracker;
    private AdminNotifications adminNotifications;
    private PluginData pluginData;
    private VanillaItemBlocker vanillaItemBlocker;
    // The materials addons add to materials.yml, see addDefaultMaterials
    private final List<DefaultMaterials> defaultMaterials = new ArrayList<>();
    private record DefaultMaterials(Class<?> owner, String resourcePath, String source) {}
    // Set while the addons are loading, the only time stats, part types and tool types can be registered
    private boolean registering;

    // The ID of the notice for servers updating from a version that had armor built in
    public static final String ARMOR_ADDON_NOTICE = "armor-addon";
    // The part and tool types that moved to DTArmorAddon
    private static final Set<String> ARMOR_PART_IDS = Set.of("armor_binding", "armor_core", "helmet_frame", "chestplate_frame", "leggings_frame", "boots_frame");
    // The part types of the official addons. materials.yml can list them when the addon isn't installed (from older
    // versions, the commented-out lines, or a material the addon added before it was removed), which is only logged in debug mode.
    private static final Map<String, Set<String>> OFFICIAL_ADDON_PART_IDS = Map.of(
            "DTArmorAddon", ARMOR_PART_IDS,
            "DTBowAddon", Set.of("bow_limbs", "crossbow_limbs", "crossbow_stock", "bowstring"));
    /***
     * The IDs of the armor tool types that were built in before armor moved to DTArmorAddon. Configs from those versions
     * can still list them, which is only logged in debug mode when the addon isn't installed, as the armor notice explains it.
     */
    public static final List<String> ARMOR_TOOL_IDS = List.of("helmet", "chestplate", "leggings", "boots");
    
    private PluginManager pm;
    // Set when the custom item plugin started before DynamicTools added its files, see onSourceFilesChanged
    private final AtomicBoolean sourceNeedsReload = new AtomicBoolean(false);
    private CustomItemSource customItemSource;
    
    private List<String> enabledCompats;
    private boolean reliqueEnabled;

    File materialsFile = new File(this.getDataFolder()+"/materials.yml");
    volatile YamlConfiguration materialsConf;

    @Override
    public void onEnable() {
        // Plugin startup logic
        pm = Bukkit.getPluginManager();

        // A config.yml from before this start means DynamicTools ran here before, so this is an update rather than a fresh install
        boolean installedBefore = new File(getDataFolder(), "config.yml").exists();
        this.pluginData = new PluginData();
        if (!pluginData.existed() && installedBefore) {
            // Updating from a version from before data.yml, which had armor built in
            pluginData.addPendingNotice(ARMOR_ADDON_NOTICE);
        }
        pluginData.setLastVersion(getPluginMeta().getVersion());
        this.adminNotifications = new AdminNotifications(pluginData);

        loadCompats();

        // disablePlugin doesn't stop onEnable from running, so stop here if a step shut the plugin down
        if (!isEnabled()) {
            return;
        }

        loadConfigs();

        if (!isEnabled()) {
            return;
        }

        installCustomItemConfigs();

        initializeRegistries();

        installAddonPartConfigs();

        generateResourcePack();

        // register events
        pm.registerEvents(new GuiListener(), this);
        pm.registerEvents(new VanillaRecipeListener(), this);
        pm.registerEvents(new WorkstationListener(), this);
        pm.registerEvents(adminNotifications, this);
        showUpdateNotices();
        if (customItemSource == CustomItemSource.ITEMSADDER) {
            // Also reloads ItemsAdder after its first load if it started before DynamicTools added its files
            pm.registerEvents(new ItemsAdderBlockRecipes(), this);
        } else {
            pm.registerEvents(new CraftEngineStartupReload(), this);
        }

        registerCommands();

        if (getConfig().getBoolean("check-for-updates", true)) {
            this.updateTracker = new UpdateTracker();
            updateTracker.checkForUpdates();
        }
    }

    /***
     * Warns servers that updated from a version that had armor built in, if they haven't installed DTArmorAddon,
     * until an admin acknowledges it.
     */
    private void showUpdateNotices() {
        if (!pluginData.getPendingNotices().contains(ARMOR_ADDON_NOTICE)) {
            return;
        }
        boolean armorInstalled = ARMOR_TOOL_IDS.stream().allMatch(id -> ToolType.fromId(id) != null);
        if (armorInstalled) {
            return;
        }
        adminNotifications.addAcknowledgeableNotice(ARMOR_ADDON_NOTICE, MiniMessage.miniMessage().deserialize(
                "<red><bold>Armor has moved!</bold></red> <yellow>DynamicTools armor is now in the official <gold>DTArmorAddon</gold>. "
                        + "Armor made before this update won't work until it's installed in <white>plugins/DynamicTools/addons</white>."),
                List.of("==================================================================================",
                        " Armor has moved out of DynamicTools and into the official DTArmorAddon.",
                        " This server was running a version of DynamicTools from before the move, so armor",
                        " made with DynamicTools won't work until DTArmorAddon is installed: put its jar in",
                        " plugins/DynamicTools/addons and restart. Existing armor works again once it's installed.",
                        "=================================================================================="));
    }

    private void registerCommands() {
        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands -> {
            DebugCommands debugCommands = new DebugCommands();
            commands.registrar().register(debugCommands.debugCore);
            CoreCommands coreCommands = new CoreCommands();
            commands.registrar().register(coreCommands.coreCommand);
        });
    }

    private void loadConfigs() {
        getLogger().info("Loading configurations");
        // Write config.yml before reading it. Reading it first loads an empty config on a fresh install, and options read
        // with their own fallback (e.g. custom-block) would then use that fallback instead of the defaults in config.yml.
        saveDefaultConfig();
        reloadConfig();

        if (!materialsFile.exists()) {
            getLogger().info("Generating materials.yml");
            this.saveResource("materials.yml",false);
        }

        materialsConf = YamlConfiguration.loadConfiguration(materialsFile);

        // Set custom material source
        this.customItemSource = chooseCustomItemSource();
        if (customItemSource == null) {
            this.getLogger().severe("No supported custom items plugin found!");
            this.getLogger().severe("DynamicTools requires a custom items plugin to function! Shutting down...");
            pm.disablePlugin(this);
        }



    }

    /***
     * Adds the DynamicTools item and block configs to the custom item source plugin only.
     */
    private void installCustomItemConfigs() {
        if (customItemSource == null) {
            return;
        }
        boolean added = switch (customItemSource) {
            case ITEMSADDER -> ItemsAdderCompat.installConfigs();
            case CRAFTENGINE -> CraftEngineCompat.installConfigs();
        };
        if (added) {
            onSourceFilesChanged("item and block configs");
        }
    }

    /***
     * Adds the custom items of the part types addons registered to the custom item source plugin. Runs after the addons
     * have loaded, unlike installCustomItemConfigs, as it needs their part types.
     */
    private void installAddonPartConfigs() {
        boolean changed = switch (customItemSource) {
            case ITEMSADDER -> ItemsAdderCompat.writeAddonPartConfig();
            case CRAFTENGINE -> CraftEngineCompat.writeAddonPartConfig();
        };
        if (changed) {
            onSourceFilesChanged("addon part items");
        }
    }

    /***
     * @return the plugin name of the custom item source
     */
    public String getCustomItemSourceName() {
        return switch (customItemSource) {
            case ITEMSADDER -> "ItemsAdder";
            case CRAFTENGINE -> "CraftEngine";
        };
    }

    /***
     * Called when DynamicTools adds or changes files in the custom item plugin's folders while starting. If that plugin
     * already started before DynamicTools (e.g. it loads at STARTUP), it has already read its files and won't see these,
     * so it gets reloaded once the server has finished starting. If it hasn't started yet, it loads them itself.
     */
    private void onSourceFilesChanged(String what) {
        if (pm.isPluginEnabled(getCustomItemSourceName())) {
            sourceNeedsReload.set(true);
            getLogger().info("Added DynamicTools " + what + " to " + getCustomItemSourceName()
                    + " after it already started, so it will reload them once the server has finished starting");
        } else {
            debug("Added DynamicTools " + what + " to " + getCustomItemSourceName() + " before it started");
        }
    }

    /***
     * @return true if the custom item plugin has to reload to see files DynamicTools added while starting.
     * Only returns true once, so the reload only runs once.
     */
    public boolean takeSourceReload() {
        return sourceNeedsReload.getAndSet(false);
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        // The close event isn't handled once the plugin is disabled, so give back the items in open GUIs before they're lost
        for (Player player : Bukkit.getOnlinePlayers()) {
            // On Folia, players owned by another thread can't be touched from here. Their GUIs close when they disconnect,
            // which gives the items back through the close event.
            if (!Bukkit.isOwnedByCurrentRegion(player)) {
                continue;
            }
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof DynamicToolsGui gui) {
                gui.returnInputs(player);
                player.closeInventory();
            }
        }

        if (customItemSource == CustomItemSource.ITEMSADDER) {
            ItemsAdderBlockRecipes.removeRecipes();
        }

        if (addonLoader != null) {
            addonLoader.disableAddons();
        }
    }

    public void initializeRegistries() {
        this.getLogger().info("Initializing internal plugin registries");
        this.modifierManager = new ModifierManager();
        this.modifierRegistry = new ModifierRegistry();
        // The built-in stats, part types and tool types, addons can add more in onLoad
        this.statRegistry = new StatRegistry();
        this.partTypeRegistry = new PartTypeRegistry();
        this.toolTypeRegistry = new ToolTypeRegistry();
        this.workstationRegistry = new WorkstationRegistry();
        this.vanillaItemBlocker = new VanillaItemBlocker();
        vanillaItemBlocker.block(item -> getConfig().getBoolean("block-vanilla-tools", false) && VanillaRecipeListener.isVanillaTool(item));

        // Modifiers have to be registered before the materials that use them are loaded
        modifierRegistry.registerModifier(new ReinforcedModifier());
        modifierRegistry.registerModifier(new FrigidModifier());
        modifierRegistry.registerModifier(new FireproofModifier());
        modifierRegistry.registerModifier(new BouncyModifier());
        modifierRegistry.registerModifier(new HasteModifier());
        modifierRegistry.registerModifier(new SharpModifier());
        modifierRegistry.registerModifier(new PoisonousModifier());
        modifierRegistry.registerModifier(new SusModifier());
        modifierRegistry.registerModifier(new WitheringModifier());
        modifierRegistry.registerModifier(new BeheadingModifier());
        modifierRegistry.registerModifier(new LifestealModifier());
        modifierRegistry.registerModifier(new LightModifier());
        modifierRegistry.registerModifier(new ConduitModifier());
        modifierRegistry.registerModifier(new DiamondTippedModifier());

        // Addons register their modifiers, stats, part types and tool types in onLoad, which has to happen before the materials are loaded
        this.addonLoader = new AddonLoader();
        registering = true;
        addonLoader.loadAddons();
        registering = false;
        // Materials and textures are set up from the stats, part and tool types, so no more can be added after this
        statRegistry.lock();
        partTypeRegistry.lock();
        toolTypeRegistry.lock();
        debug(statRegistry.getStats().size() + " stats, " + partTypeRegistry.getPartTypes().size() + " part types and "
                + toolTypeRegistry.getToolTypes().size() + " tool types registered");
        installDefaultMaterials();

        // Custom attributes have to be loaded before the materials that set them
        this.customAttributes = CustomAttribute.loadAll(loadCustomAttributesFile());
        this.toolMaterialRegistry = loadToolMaterials();

        this.partManager = new PartManager();
    }

    /***
     * Reloads config.yml and materials.yml and replaces the tool materials. Modifiers stay registered,
     * and textures are not regenerated. If either file has invalid YAML, nothing is changed.
     * @return the number of materials loaded
     */
    public int reloadConfigs() throws IOException, InvalidConfigurationException {
        saveDefaultConfig();
        if (!materialsFile.exists()) {
            saveResource("materials.yml", false);
        }

        // Load both files before changing anything, so a typo doesn't leave the plugin with no config or materials
        new YamlConfiguration().load(new File(getDataFolder(), "config.yml"));
        YamlConfiguration newMaterialsConf = new YamlConfiguration();
        newMaterialsConf.load(materialsFile);
        if (!customAttributesFile.exists()) {
            saveResource("custom-attributes.yml", false);
        }
        YamlConfiguration newCustomAttributesConf = new YamlConfiguration();
        newCustomAttributesConf.load(customAttributesFile);

        reloadConfig();
        materialsConf = newMaterialsConf;
        customAttributes = CustomAttribute.loadAll(newCustomAttributesConf);
        toolMaterialRegistry = loadToolMaterials();
        if (modifierRegistry.getModifier("beheading") instanceof BeheadingModifier beheading) {
            beheading.loadHeads();
        }
        addonLoader.reloadAddons();
        return toolMaterialRegistry.getMaterials().size();
    }

    /***
     * @return the custom item source config.yml currently asks for, or null if none of the supported plugins are installed
     */
    public CustomItemSource chooseCustomItemSource() {
        if (enabledCompats.contains(getConfig().getString("preferred-custom-item-plugin"))) {
            return CustomItemSource.valueOf(getConfig().getString("preferred-custom-item-plugin").toUpperCase(Locale.ROOT));
        } else if (!enabledCompats.isEmpty()) {
            return CustomItemSource.valueOf(enabledCompats.getFirst().toUpperCase(Locale.ROOT));
        }
        return null;
    }

    private ToolMaterialRegistry loadToolMaterials() {
        ToolMaterialRegistry registry = new ToolMaterialRegistry();
        List<Stat> stats = Stat.values();
        // Part types in materials.yml that aren't registered, e.g. from an addon that isn't installed
        Set<String> unknownParts = new TreeSet<>();

        materialsConf.getConfigurationSection("").getKeys(false).forEach(mat -> {
            String id = mat.toLowerCase(Locale.ROOT);
            List<PartType> validParts = new ArrayList<>();
            List<String> whitelist = materialsConf.getStringList(mat+".part-whitelist");
            if (!whitelist.isEmpty()) {
                validParts.addAll(readParts(whitelist, unknownParts));
            } else {
                // Every part type the material can make by default (most can be made from anything) or lists in extra-parts,
                // without the blacklisted ones
                Set<PartType> extraParts = readParts(materialsConf.getStringList(mat+".extra-parts"), unknownParts);
                for (PartType partType : PartType.values()) {
                    if (partType.isDefaultFor(id) || extraParts.contains(partType)) {
                        validParts.add(partType);
                    }
                }
                validParts.removeAll(readParts(materialsConf.getStringList(mat+".part-blacklist"), unknownParts));
            }

            Map<Modifier,Integer> modifiers = new LinkedHashMap<>();
            ConfigurationSection modifiersSection = materialsConf.getConfigurationSection(mat+".modifiers");
            if (modifiersSection != null) {
                for (String modifierId : modifiersSection.getKeys(false)) {
                    Modifier modifier = modifierRegistry.getModifier(modifierId.toLowerCase(Locale.ROOT));
                    if (modifier == null) {
                        // Heavy moved to DTArmorAddon along with the armor it goes on, which the armor notice already explains
                        if (modifierId.equalsIgnoreCase("heavy")) {
                            debug("Ignoring the heavy modifier in material " + mat + ", as DTArmorAddon isn't installed");
                        } else {
                            this.getLogger().warning("Unknown modifier "+modifierId+" in material "+mat);
                        }
                        continue;
                    }
                    modifiers.put(modifier, modifiersSection.getInt(modifierId, 1));
                }
            }

            // Each stat's value and multiplier, from stats.<key> and multipliers.<key>, or the stat's defaults
            double[] values = new double[stats.size()];
            double[] multipliers = new double[stats.size()];
            for (int i = 0; i < stats.size(); i++) {
                Stat stat = stats.get(i);
                values[i] = materialsConf.getDouble(mat + ".stats." + stat.getConfigKey(), stat.getDefaultValue(id));
                multipliers[i] = materialsConf.getDouble(mat + ".multipliers." + stat.getMultiplierKey(), stat.getDefaultMultiplier());
            }

            ToolMaterial material = new ToolMaterial(
                    id,
                    materialsConf.getString(mat+".display-name"),
                    materialsConf.getInt(mat+".stats.miningLevel"),
                    values,
                    multipliers,
                    validParts,
                    materialsConf.getStringList(mat+".materials"),
                    modifiers,
                    loadMaterialColors(mat),
                    CustomItemData.load(materialsConf.getConfigurationSection(mat+".custom-data"), mat),
                    materialsConf.getDouble(mat+".material-cost-ratio", 1.0),
                    CustomAttribute.loadMaterialValues(materialsConf.getConfigurationSection(mat+".custom-attributes"), customAttributes, mat)
            );

            registry.registerToolMaterial(material);
            debug("Loaded material " + material.getId() + " with " + validParts.size() + " valid parts and " + modifiers.size() + " modifiers"
                    + (material.getColors() == null ? ", no texture colors" : ""));
        });

        if (!unknownParts.isEmpty()) {
            Set<String> others = new TreeSet<>(unknownParts);
            OFFICIAL_ADDON_PART_IDS.forEach((addon, ids) -> {
                Set<String> fromAddon = new TreeSet<>(unknownParts);
                fromAddon.retainAll(ids);
                if (!fromAddon.isEmpty()) {
                    others.removeAll(fromAddon);
                    debug("Ignoring the part types in materials.yml from " + addon + ", which isn't installed: " + String.join(", ", fromAddon));
                }
            });
            if (!others.isEmpty()) {
                getLogger().warning("materials.yml lists part types that don't exist, so they're ignored: " + String.join(", ", others)
                        + ". They may be from an addon that isn't installed.");
            }
        }

        // A part no material can make means the tool types made from it can't be crafted, e.g. when materials.yml already
        // had a material with the ID an addon's default material uses
        Set<PartType> makeable = new HashSet<>();
        registry.getMaterials().forEach(material -> makeable.addAll(material.getValidParts()));
        for (PartType partType : PartType.values()) {
            if (makeable.contains(partType)) {
                continue;
            }
            List<String> usedIn = ToolType.values().stream().filter(toolType -> toolType.getParts().contains(partType))
                    .map(ToolType::getId).toList();
            if (!usedIn.isEmpty()) {
                getLogger().warning("No material in materials.yml can make " + partType.getId() + ", so these can't be crafted: "
                        + String.join(", ", usedIn) + ". Add " + partType.name() + " to a material's part-whitelist or extra-parts.");
            }
        }
        return registry;
    }

    /***
     * @return the part types with these IDs, adding the IDs that aren't registered to unknown
     */
    private Set<PartType> readParts(List<String> ids, Set<String> unknown) {
        Set<PartType> parts = new LinkedHashSet<>();
        for (String partId : ids) {
            PartType partType = PartType.fromId(partId);
            if (partType == null) {
                unknown.add(partId.toLowerCase(Locale.ROOT));
            } else {
                parts.add(partType);
            }
        }
        return parts;
    }

    /***
     * Adds materials to the end of materials.yml for an addon, e.g. a material its parts are made from, so server owners
     * can see and change them like any other material. Call it in the addon's onLoad. Each material is only ever added
     * once: if materials.yml already has a material with its ID, or the server owner removes it later, it isn't added.
     * @param addon the addon adding them
     * @param resourcePath the path of a YAML file in the addon's jar, in the same format as materials.yml.
     *                     Use a path DynamicTools doesn't have, e.g. "myaddon-materials.yml".
     * @throws IllegalStateException if it's called outside of an addon's onLoad
     */
    public void addDefaultMaterials(DynamicToolsAddon addon, String resourcePath) {
        if (!registering) {
            throw new IllegalStateException("Default materials can only be added in an addon's onLoad");
        }
        defaultMaterials.add(new DefaultMaterials(addon.getClass(), resourcePath, addonLoader.getName(addon)));
    }

    /***
     * Appends the default materials from addons that materials.yml doesn't have and that weren't added before.
     */
    private void installDefaultMaterials() {
        boolean changed = false;
        for (DefaultMaterials source : defaultMaterials) {
            YamlConfiguration defaults;
            try (InputStream in = AddonResources.open(source.owner(), source.resourcePath())) {
                if (in == null) {
                    getLogger().warning(source.source() + " tried to add the materials in " + source.resourcePath() + ", which isn't in its jar");
                    continue;
                }
                defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException e) {
                getLogger().log(Level.WARNING, "Could not read " + source.resourcePath() + " of " + source.source(), e);
                continue;
            }
            for (String id : defaults.getKeys(false)) {
                if (materialsConf.contains(id) || pluginData.isMaterialInstalled(id)) {
                    pluginData.markMaterialInstalled(id);
                    continue;
                }
                try {
                    // The default materials.yml has the official addons' materials commented out, to show what they add
                    if (uncommentMaterial(id)) {
                        pluginData.markMaterialInstalled(id);
                        getLogger().info("Uncommented the material " + id + " in materials.yml for " + source.source());
                        changed = true;
                        continue;
                    }
                    YamlConfiguration material = new YamlConfiguration();
                    material.set(id, defaults.get(id));
                    String text = "\n# Added by " + source.source() + ". If you remove it, it won't be added again.\n" + material.saveToString();
                    Files.writeString(materialsFile.toPath(), text, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
                    pluginData.markMaterialInstalled(id);
                    getLogger().info("Added the material " + id + " from " + source.source() + " to materials.yml");
                    changed = true;
                } catch (IOException e) {
                    getLogger().log(Level.WARNING, "Could not add the material " + id + " to materials.yml", e);
                }
            }
        }
        if (changed) {
            materialsConf = YamlConfiguration.loadConfiguration(materialsFile);
        }
    }

    /***
     * Uncomments a material that's commented out in materials.yml: a "#id:" line and the "#  " lines after it.
     * @return true if it was found and uncommented, false if it isn't there or uncommenting it doesn't give valid YAML
     */
    private boolean uncommentMaterial(String id) throws IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(materialsFile.toPath(), StandardCharsets.UTF_8));
        int start = lines.indexOf("#" + id + ":");
        if (start < 0) {
            return false;
        }
        lines.set(start, id + ":");
        for (int i = start + 1; i < lines.size() && lines.get(i).startsWith("#  "); i++) {
            lines.set(i, lines.get(i).substring(1));
        }
        String text = String.join("\n", lines) + "\n";
        YamlConfiguration check = new YamlConfiguration();
        try {
            check.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            return false;
        }
        if (!check.isConfigurationSection(id)) {
            return false;
        }
        Files.writeString(materialsFile.toPath(), text, StandardCharsets.UTF_8);
        return true;
    }

    /***
     * @return the material's texture colors, or null if it has none or they're invalid.
     */
    private MaterialColors loadMaterialColors(String mat) {
        ConfigurationSection colorsSection = materialsConf.getConfigurationSection(mat+".colors");
        if (colorsSection == null) {
            return null;
        }
        TextColor light = TextColor.fromHexString(colorsSection.getString("light", ""));
        TextColor medium = TextColor.fromHexString(colorsSection.getString("medium", ""));
        TextColor dark = TextColor.fromHexString(colorsSection.getString("dark", ""));
        if (light == null || medium == null || dark == null) {
            this.getLogger().warning("Material "+mat+" needs light, medium and dark colors as hex codes like \"#a1b2c3\". Its parts won't have textures.");
            return null;
        }
        return new MaterialColors(light.value(), medium.value(), dark.value());
    }

    /***
     * Generates the part and tool textures and models into the custom item source plugin's resource pack folder.
     */
    private void generateResourcePack() {
        if (!getConfig().getBoolean("resource-pack.generate", true)) {
            return;
        }
        Path assetsFolder = getResourcePackAssetsFolder();
        if (assetsFolder == null) {
            return;
        }

        getLogger().info("Generating resource pack files");
        try {
            int changed = new ResourcePackGenerator().generate(assetsFolder);
            debug(changed + " resource pack files changed in " + assetsFolder);
            if (changed > 0) {
                getLogger().info("Updated " + changed + " resource pack files in " + assetsFolder);
                onSourceFilesChanged("textures and models");
            }
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not generate the resource pack files", e);
        }
    }

    /***
     * @return the assets/dynamictools folder in the custom item source plugin's resource pack, or null if the plugin isn't installed
     */
    public Path getResourcePackAssetsFolder() {
        return switch (customItemSource) {
            case ITEMSADDER -> ItemsAdderCompat.getAssetsFolder();
            case CRAFTENGINE -> CraftEngineCompat.getAssetsFolder();
        };
    }

    /***
     * @return the console command that makes the custom item source plugin rebuild its resource pack
     */
    public String getResourcePackRebuildCommand() {
        return switch (customItemSource) {
            case ITEMSADDER -> "iazip";
            case CRAFTENGINE -> "ce reload all";
        };
    }

    public void loadCompats() {
        this.getLogger().info("Loading plugin compatibility modules");
        enabledCompats = new ArrayList<>();
        if (pm.getPlugin("ItemsAdder") != null) {
            enabledCompats.add("ItemsAdder");
        }
        if (pm.getPlugin("CraftEngine") != null) {
            enabledCompats.add("CraftEngine");
        }
        if (enabledCompats.isEmpty()) {
            this.getLogger().severe("No supported custom items plugin found!");
            this.getLogger().severe("DynamicTools requires a custom items plugin to function! Shutting down...");
            pm.disablePlugin(this);
        }
        
        // Load other compats after checking for a valid custom item plugin first
        // Kept out of enabledCompats, which only lists custom item plugins
        reliqueEnabled = pm.getPlugin("Relique") != null;
        if (reliqueEnabled) {
            this.getLogger().info("Relique found, relics will count towards custom attributes");
        }
    }

    /***
     * @return true if Relique is installed, so equipped relics count towards custom attributes
     */
    public boolean isReliqueEnabled() {
        return reliqueEnabled;
    }

    /***
     * Logs a message if debug-mode is on in config.yml.
     */
    public void debug(String message) {
        if (getConfig().getBoolean("debug-mode", false)) {
            getLogger().info("[Debug] " + message);
        }
    }

    public ToolMaterialRegistry getToolMaterialRegistry() {
        return toolMaterialRegistry;
    }

    public PartManager getPartManager() {
        return partManager;
    }

    public ModifierRegistry getModifierRegistry() {
        return modifierRegistry;
    }

    /***
     * @return the stats materials have and tools are made with, which addons can add to in onLoad
     */
    public StatRegistry getStatRegistry() {
        return statRegistry;
    }

    /***
     * @return the vanilla items that can't be crafted, which addons can add to
     */
    public VanillaItemBlocker getVanillaItemBlocker() {
        return vanillaItemBlocker;
    }

    /***
     * @return what DynamicTools remembers between restarts, in data.yml
     */
    public PluginData getPluginData() {
        return pluginData;
    }

    /***
     * @return the part types, which addons can add to in onLoad
     */
    public PartTypeRegistry getPartTypeRegistry() {
        return partTypeRegistry;
    }

    /***
     * @return the tool types, which addons can add to in onLoad
     */
    public ToolTypeRegistry getToolTypeRegistry() {
        return toolTypeRegistry;
    }

    /***
     * @return the workstations that can be opened with /dt open, which addons and plugins can add to
     */
    public WorkstationRegistry getWorkstationRegistry() {
        return workstationRegistry;
    }

    /***
     * @return the attributes from custom-attributes.yml, by ID
     */
    public Map<String, CustomAttribute> getCustomAttributes() {
        return customAttributes;
    }

    /***
     * Reads custom-attributes.yml, creating it if it doesn't exist.
     */
    private YamlConfiguration loadCustomAttributesFile() {
        if (!customAttributesFile.exists()) {
            getLogger().info("Generating custom-attributes.yml");
            saveResource("custom-attributes.yml", false);
        }
        return YamlConfiguration.loadConfiguration(customAttributesFile);
    }

    public ModifierManager getModifierManager() {
        return modifierManager;
    }

    /***
     * Sends notices to the players with the dynamictools.notifications permission.
     */
    public AdminNotifications getAdminNotifications() {
        return adminNotifications;
    }

    public UpdateTracker getUpdateTracker() {
        return updateTracker;
    }

    public AddonLoader getAddonLoader() {
        return addonLoader;
    }
    
    public List<String> getEnabledCompats() {
        return enabledCompats;
    }

    public YamlConfiguration getMaterialsConf() {
        return materialsConf;
    }

    public File getMaterialsFile() {
        return materialsFile;
    }

    public CustomItemSource getCustomItemSource() {
        return customItemSource;
    }
}
