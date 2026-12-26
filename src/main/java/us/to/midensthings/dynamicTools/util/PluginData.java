package us.to.midensthings.dynamicTools.util;

import org.bukkit.configuration.file.YamlConfiguration;
import us.to.midensthings.dynamicTools.DynamicTools;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

/***
 * What DynamicTools remembers between restarts that isn't a setting, in plugins/DynamicTools/data.yml: the last version
 * that ran, the admin notices that were acknowledged, and the default materials addons have added to materials.yml.
 */
public class PluginData {
    private final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);
    private final File file;
    private final YamlConfiguration data;
    private final boolean existed;

    public PluginData() {
        this.file = new File(plugin.getDataFolder(), "data.yml");
        this.existed = file.exists();
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    /***
     * @return true if data.yml was there when DynamicTools started, false on a fresh install or when updating from a
     * version from before it was added
     */
    public boolean existed() {
        return existed;
    }

    /***
     * @return the version of DynamicTools that ran last, or null if none has recorded it yet
     */
    public String getLastVersion() {
        return data.getString("last-version");
    }

    public void setLastVersion(String version) {
        data.set("last-version", version);
        save();
    }

    /***
     * @return the IDs of the notices waiting to be acknowledged, e.g. ones that only apply to servers that updated
     */
    public synchronized Set<String> getPendingNotices() {
        return new LinkedHashSet<>(data.getStringList("pending-notices"));
    }

    public synchronized void addPendingNotice(String id) {
        Set<String> pending = getPendingNotices();
        if (pending.add(id)) {
            data.set("pending-notices", new ArrayList<>(pending));
            save();
        }
    }

    public synchronized boolean isAcknowledged(String id) {
        return data.getStringList("acknowledged-notices").contains(id);
    }

    /***
     * Marks a notice as acknowledged, so it's never shown again.
     */
    public synchronized void acknowledge(String id) {
        Set<String> pending = getPendingNotices();
        pending.remove(id);
        data.set("pending-notices", new ArrayList<>(pending));
        Set<String> acknowledged = new LinkedHashSet<>(data.getStringList("acknowledged-notices"));
        acknowledged.add(id);
        data.set("acknowledged-notices", new ArrayList<>(acknowledged));
        save();
    }

    /***
     * @return true if a default material was added to materials.yml before, so it isn't added again after being removed
     */
    public synchronized boolean isMaterialInstalled(String id) {
        return data.getStringList("installed-materials").contains(id);
    }

    public synchronized void markMaterialInstalled(String id) {
        List<String> installed = new ArrayList<>(data.getStringList("installed-materials"));
        if (!installed.contains(id)) {
            installed.add(id);
            data.set("installed-materials", installed);
            save();
        }
    }

    private synchronized void save() {
        data.options().setHeader(List.of("Used by DynamicTools to remember things between restarts. Don't edit this file."));
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save data.yml", e);
        }
    }
}
