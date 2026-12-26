package us.to.midensthings.dynamicTools.addons;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import us.to.midensthings.dynamicTools.DynamicTools;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.stream.Stream;

/***
 * Loads the addon jars in plugins/DynamicTools/addons. See DynamicToolsAddon for how to make an addon.
 */
public class AddonLoader {
    private final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);

    private record LoadedAddon(String name, DynamicToolsAddon addon, AddonClassLoader classLoader, String version) {}

    // Addon name -> addon, in load order
    private final Map<String, LoadedAddon> addons = new LinkedHashMap<>();

    /***
     * An addon jar found in the addons folder, before it's loaded.
     */
    private record Candidate(Path jar, YamlConfiguration description, String name) {
        List<String> addonDependencies(boolean includeSoft) {
            List<String> dependencies = new ArrayList<>(description.getStringList("addon-depend"));
            if (includeSoft) {
                dependencies.addAll(description.getStringList("addon-softdepend"));
            }
            return dependencies;
        }
    }

    /***
     * Loads every addon in the addons folder and runs its onLoad. Addons load after the addons they depend on
     * (addon-depend and addon-softdepend in addon.yml), otherwise in the order of their file names.
     * An addon that fails to load is skipped without affecting the others, except the addons that depend on it.
     */
    public void loadAddons() {
        Path folder = plugin.getDataFolder().toPath().resolve("addons");
        List<Path> jars;
        try {
            Files.createDirectories(folder);
            try (Stream<Path> files = Files.list(folder)) {
                jars = files.filter(file -> file.getFileName().toString().endsWith(".jar")).sorted().toList();
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read the addons folder", e);
            return;
        }

        Map<String, Candidate> candidates = new LinkedHashMap<>();
        for (Path jar : jars) {
            String fileName = jar.getFileName().toString();
            YamlConfiguration description = readDescription(jar);
            if (description == null) {
                plugin.getLogger().warning("Skipping addon " + fileName + ", it has no addon.yml");
                continue;
            }
            String name = description.getString("name");
            if (name == null || description.getString("main") == null) {
                plugin.getLogger().warning("Skipping addon " + fileName + ", its addon.yml needs a name and main");
                continue;
            }
            if (candidates.containsKey(name)) {
                plugin.getLogger().warning("Skipping addon " + fileName + ", an addon named " + name + " is already loaded");
                continue;
            }
            candidates.put(name, new Candidate(jar, description, name));
        }

        for (Candidate candidate : loadOrder(candidates)) {
            loadAddon(candidate);
        }
        if (!addons.isEmpty()) {
            plugin.getLogger().info("Loaded " + addons.size() + " addon(s): " + String.join(", ", addons.keySet()));
        }
    }

    /***
     * @return the addons in an order where each comes after the addons it depends on. Addons in a dependency loop are left out.
     */
    private List<Candidate> loadOrder(Map<String, Candidate> candidates) {
        List<Candidate> order = new ArrayList<>();
        Set<String> done = new HashSet<>();
        Set<String> visiting = new HashSet<>();
        for (Candidate candidate : candidates.values()) {
            visit(candidate, candidates, order, done, visiting);
        }
        return order;
    }

    private boolean visit(Candidate candidate, Map<String, Candidate> candidates, List<Candidate> order, Set<String> done, Set<String> visiting) {
        if (done.contains(candidate.name())) {
            return true;
        }
        if (!visiting.add(candidate.name())) {
            plugin.getLogger().warning("Skipping addon " + candidate.name() + ", it's in a loop of addons that depend on each other");
            return false;
        }
        boolean ok = true;
        for (String dependency : candidate.addonDependencies(true)) {
            Candidate other = candidates.get(dependency);
            if (other != null && !visit(other, candidates, order, done, visiting)) {
                ok = false;
            }
        }
        visiting.remove(candidate.name());
        done.add(candidate.name());
        if (ok) {
            order.add(candidate);
        }
        return ok;
    }

    private void loadAddon(Candidate candidate) {
        Path jar = candidate.jar();
        String fileName = jar.getFileName().toString();
        YamlConfiguration description = candidate.description();
        String name = candidate.name();
        String mainClass = description.getString("main");

        // The class loaders of the addons and plugins the addon can use, addons first
        List<ClassLoader> dependencyLoaders = new ArrayList<>();
        for (String dependency : candidate.addonDependencies(false)) {
            LoadedAddon dependencyAddon = addons.get(dependency);
            if (dependencyAddon == null) {
                plugin.getLogger().warning("Skipping addon " + name + ", it needs the addon " + dependency + " which isn't installed or didn't load");
                return;
            }
            dependencyLoaders.add(dependencyAddon.classLoader());
        }
        for (String dependency : description.getStringList("addon-softdepend")) {
            LoadedAddon dependencyAddon = addons.get(dependency);
            if (dependencyAddon != null) {
                dependencyLoaders.add(dependencyAddon.classLoader());
            }
        }
        for (String dependency : description.getStringList("depend")) {
            Plugin dependencyPlugin = Bukkit.getPluginManager().getPlugin(dependency);
            if (dependencyPlugin == null) {
                plugin.getLogger().warning("Skipping addon " + name + ", it needs the plugin " + dependency + " which isn't installed");
                return;
            }
            dependencyLoaders.add(dependencyPlugin.getClass().getClassLoader());
        }
        for (String dependency : description.getStringList("softdepend")) {
            Plugin dependencyPlugin = Bukkit.getPluginManager().getPlugin(dependency);
            if (dependencyPlugin != null) {
                dependencyLoaders.add(dependencyPlugin.getClass().getClassLoader());
            }
        }

        AddonClassLoader classLoader = null;
        try {
            classLoader = new AddonClassLoader(jar, plugin.getClass().getClassLoader(), dependencyLoaders);
            Class<?> main = Class.forName(mainClass, true, classLoader);
            if (!DynamicToolsAddon.class.isAssignableFrom(main)) {
                plugin.getLogger().warning("Skipping addon " + name + ", " + mainClass + " doesn't implement DynamicToolsAddon");
                classLoader.close();
                return;
            }
            DynamicToolsAddon addon = (DynamicToolsAddon) main.getDeclaredConstructor().newInstance();
            // Added before onLoad so the addon can use getDataFolder and loadConfig in it
            addons.put(name, new LoadedAddon(name, addon, classLoader, description.getString("version", "")));
            addon.onLoad(plugin);
            plugin.debug("Loaded addon " + name + " " + description.getString("version", "") + " from " + fileName);
        } catch (Throwable e) {
            // Throwable so a missing class (NoClassDefFoundError) in one addon doesn't stop the plugin from enabling
            plugin.getLogger().log(Level.SEVERE, "Could not load addon " + name + " from " + fileName, e);
            addons.remove(name);
            closeQuietly(classLoader);
        }
    }

    private YamlConfiguration readDescription(Path jar) {
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry entry = jarFile.getJarEntry("addon.yml");
            if (entry == null) {
                return null;
            }
            try (InputStream in = jarFile.getInputStream(entry)) {
                return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read " + jar.getFileName(), e);
            return null;
        }
    }

    /***
     * Runs every addon's onDisable and closes their jars.
     */
    public void disableAddons() {
        for (LoadedAddon loaded : addons.values()) {
            try {
                loaded.addon().onDisable();
            } catch (Throwable e) {
                plugin.getLogger().log(Level.SEVERE, "Error while disabling addon " + loaded.name(), e);
            }
            closeQuietly(loaded.classLoader());
        }
        addons.clear();
    }

    private void closeQuietly(AddonClassLoader classLoader) {
        if (classLoader == null) {
            return;
        }
        try {
            classLoader.close();
        } catch (IOException ignored) {
        }
    }

    /***
     * Runs every addon's onReload, after /dt reload has reloaded DynamicTools' own config files.
     */
    public void reloadAddons() {
        for (LoadedAddon loaded : addons.values()) {
            try {
                loaded.addon().onReload();
            } catch (Throwable e) {
                plugin.getLogger().log(Level.SEVERE, "Error while reloading addon " + loaded.name(), e);
            }
        }
    }

    public List<String> getAddonNames() {
        return List.copyOf(addons.keySet());
    }

    /***
     * @return true if an addon with this name (from its addon.yml) is loaded
     */
    public boolean isLoaded(String name) {
        return addons.containsKey(name);
    }

    /***
     * @return the version in the addon's addon.yml, or null if no addon with this name is loaded
     */
    public String getVersion(String name) {
        LoadedAddon loaded = addons.get(name);
        return loaded == null ? null : loaded.version();
    }

    /***
     * @return the addon's own folder for its config files, plugins/DynamicTools/addons/&lt;name&gt;, created if it doesn't exist
     * @throws IllegalArgumentException if the addon isn't loaded by DynamicTools
     */
    public Path getDataFolder(DynamicToolsAddon addon) {
        Path folder = plugin.getDataFolder().toPath().resolve("addons").resolve(find(addon).name());
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not create the folder " + folder, e);
        }
        return folder;
    }

    /***
     * Loads a config file from the addon's data folder (see getDataFolder), copying the file of the same name from the
     * root of the addon's jar first if it doesn't exist yet. Options missing from the file fall back to the jar's copy.
     * Call it again in onReload to pick up changes.
     * @param fileName e.g. "config.yml"
     */
    public YamlConfiguration loadConfig(DynamicToolsAddon addon, String fileName) {
        Path file = getDataFolder(addon).resolve(fileName);
        YamlConfiguration defaults = null;
        try (InputStream in = AddonResources.open(addon.getClass(), fileName)) {
            if (in != null) {
                byte[] bytes = in.readAllBytes();
                if (!Files.exists(file)) {
                    Files.write(file, bytes);
                }
                defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(new java.io.ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not copy " + fileName + " of addon " + find(addon).name(), e);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
        if (defaults != null) {
            config.setDefaults(defaults);
        }
        return config;
    }

    /***
     * @return the addon's name from its addon.yml
     * @throws IllegalArgumentException if the addon isn't loaded by DynamicTools
     */
    public String getName(DynamicToolsAddon addon) {
        return find(addon).name();
    }

    private LoadedAddon find(DynamicToolsAddon addon) {
        for (LoadedAddon loaded : addons.values()) {
            if (loaded.addon() == addon) {
                return loaded;
            }
        }
        throw new IllegalArgumentException(addon.getClass().getName() + " isn't an addon loaded by DynamicTools");
    }
}
