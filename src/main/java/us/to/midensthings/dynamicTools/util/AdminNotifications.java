package us.to.midensthings.dynamicTools.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import us.to.midensthings.dynamicTools.DynamicTools;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/***
 * Sends DynamicTools notices to admins: the players with the dynamictools.notifications permission (op by default).
 * Notices added with addJoinNotice are also shown to every admin who joins later, e.g. that an update is available.
 * Notices added with addAcknowledgeableNotice keep being shown, in chat and the console on every start, until an admin
 * clicks their "I understand" button or runs /dt acknowledge &lt;id&gt;.
 * Safe to call from any thread.
 */
public class AdminNotifications implements Listener {
    public static final String PERMISSION = "dynamictools.notifications";
    private static final Component PREFIX = MiniMessage.miniMessage().deserialize("<dark_gray>[<gold>DynamicTools</gold>]</dark_gray> ");
    // Shown a moment after joining so the notice isn't buried under the join messages
    private static final long JOIN_DELAY_TICKS = 40L;

    private final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);
    private final PluginData data;
    private final List<Component> joinNotices = new CopyOnWriteArrayList<>();
    // Acknowledgeable notices that haven't been acknowledged yet, by ID, with their button
    private final Map<String, Component> pendingNotices = new ConcurrentHashMap<>();

    public AdminNotifications(PluginData data) {
        this.data = data;
    }

    /***
     * Sends the notice to the admins who are online now.
     */
    public void notifyAdmins(Component notice) {
        Component message = PREFIX.append(notice);
        for (Player player : Bukkit.getOnlinePlayers()) {
            Schedulers.runFor(player, () -> {
                if (player.hasPermission(PERMISSION)) {
                    player.sendMessage(message);
                }
            });
        }
    }

    /***
     * Sends the notice to the admins who are online now, and to every admin who joins until the server stops.
     */
    public void addJoinNotice(Component notice) {
        joinNotices.add(notice);
        notifyAdmins(notice);
    }

    /***
     * Shows a notice that's important enough to keep showing until an admin says they've read it: logged as a warning
     * now (and on every start until then), and sent to admins now and whenever they join, with an "I understand"
     * button. Does nothing if the notice was already acknowledged.
     * @param id the notice's ID, used by /dt acknowledge. Only lowercase letters, numbers, - and _.
     * @param notice the chat message
     * @param consoleLines the lines logged to the console
     * @return true if the notice is shown, false if it was already acknowledged
     */
    public boolean addAcknowledgeableNotice(String id, Component notice, List<String> consoleLines) {
        if (data.isAcknowledged(id)) {
            return false;
        }
        for (String line : consoleLines) {
            plugin.getLogger().warning(line);
        }
        plugin.getLogger().warning("Run \"dt acknowledge " + id + "\" (or click \"I understand\" in chat) to stop seeing this message.");
        Component message = notice.append(Component.space()).append(MiniMessage.miniMessage().deserialize(
                "<click:run_command:'/dt acknowledge " + id + "'><hover:show_text:'<gray>Stop showing this notice'>"
                        + "<green>[I understand]</green></hover></click>"));
        pendingNotices.put(id, message);
        notifyAdmins(message);
        return true;
    }

    /***
     * Stops an acknowledgeable notice from being shown again, on this and every later start.
     * @return false if there's no notice with that ID waiting to be acknowledged
     */
    public boolean acknowledge(String id) {
        if (pendingNotices.remove(id) == null) {
            return false;
        }
        data.acknowledge(id);
        plugin.getLogger().info("The notice " + id + " was acknowledged and won't be shown again");
        return true;
    }

    /***
     * @return the IDs of the acknowledgeable notices waiting to be acknowledged
     */
    public Set<String> getPendingNotices() {
        return Set.copyOf(pendingNotices.keySet());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (joinNotices.isEmpty() && pendingNotices.isEmpty()) {
            return;
        }
        Player player = e.getPlayer();
        player.getScheduler().runDelayed(plugin, task -> {
            if (!player.hasPermission(PERMISSION)) {
                return;
            }
            for (Component notice : pendingNotices.values()) {
                player.sendMessage(PREFIX.append(notice));
            }
            for (Component notice : joinNotices) {
                player.sendMessage(PREFIX.append(notice));
            }
        }, null, JOIN_DELAY_TICKS);
    }
}
