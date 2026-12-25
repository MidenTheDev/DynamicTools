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
import java.util.concurrent.CopyOnWriteArrayList;

/***
 * Sends DynamicTools notices to admins: the players with the dynamictools.notifications permission (op by default).
 * Notices added with addJoinNotice are also shown to every admin who joins later, e.g. that an update is available.
 * Safe to call from any thread.
 */
public class AdminNotifications implements Listener {
    public static final String PERMISSION = "dynamictools.notifications";
    private static final Component PREFIX = MiniMessage.miniMessage().deserialize("<dark_gray>[<gold>DynamicTools</gold>]</dark_gray> ");
    // Shown a moment after joining so the notice isn't buried under the join messages
    private static final long JOIN_DELAY_TICKS = 40L;

    private final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);
    private final List<Component> joinNotices = new CopyOnWriteArrayList<>();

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

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (joinNotices.isEmpty()) {
            return;
        }
        Player player = e.getPlayer();
        player.getScheduler().runDelayed(plugin, task -> {
            if (!player.hasPermission(PERMISSION)) {
                return;
            }
            for (Component notice : joinNotices) {
                player.sendMessage(PREFIX.append(notice));
            }
        }, null, JOIN_DELAY_TICKS);
    }
}
