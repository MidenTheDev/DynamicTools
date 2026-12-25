package us.to.midensthings.dynamicTools.gui;

import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/***
 * The workstations addons and plugins add, which can be opened with /dt open &lt;id&gt; [player].
 * The Part Crafter, Part Assembler and Tool Inspector have their own /dt open commands and aren't in here.
 * Workstations can be registered at any time.
 */
public class WorkstationRegistry {
    // The names of the built-in /dt open commands, which workstations can't use
    private static final Set<String> RESERVED = Set.of("partcrafter", "partassembler", "toolinspector");

    private final Map<String, Workstation> workstations = new ConcurrentHashMap<>();

    /***
     * @throws IllegalArgumentException if the ID is invalid, already registered, or the name of a built-in GUI
     */
    public void register(Workstation workstation) {
        String id = workstation.id();
        if (!id.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid workstation ID " + id + ", only lowercase letters, numbers and _ are allowed");
        }
        if (RESERVED.contains(id)) {
            throw new IllegalArgumentException("The workstation ID " + id + " is used by a built-in GUI");
        }
        if (workstations.putIfAbsent(id, workstation) != null) {
            throw new IllegalArgumentException("A workstation with the ID " + id + " is already registered");
        }
    }

    /***
     * Removes a workstation, e.g. when the plugin that added it is disabled.
     * @return true if there was a workstation with this ID
     */
    public boolean unregister(String id) {
        return workstations.remove(id.toLowerCase(Locale.ROOT)) != null;
    }

    /***
     * @return the workstation with this ID (any case), or null if there isn't one
     */
    public Workstation get(String id) {
        return id == null ? null : workstations.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<Workstation> getWorkstations() {
        return Collections.unmodifiableCollection(workstations.values());
    }
}
