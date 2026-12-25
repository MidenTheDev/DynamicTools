package us.to.midensthings.dynamicTools.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import us.to.midensthings.dynamicTools.DynamicTools;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.logging.Logger;

public class UpdateTracker {
    private static final String PROJECT_SLUG = "dynamic-tools";
    private static final String DOWNLOAD_URL = "https://modrinth.com/plugin/" + PROJECT_SLUG + "/versions";
    private static final String VERSIONS_URL = "https://api.modrinth.com/v2/project/" + PROJECT_SLUG + "/version?loaders=%5B%22paper%22%5D";

    private final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);
    private final Logger logger = plugin.getLogger();
    private final String currentVersion = plugin.getPluginMeta().getVersion();

    private volatile String latestVersion;

    public void checkForUpdates() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(VERSIONS_URL))
                .header("User-Agent", "MidenTheDev/DynamicTools/" + currentVersion)
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        // off main thread
        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) {
                        logger.warning("Update check failed: Modrinth returned HTTP " + response.statusCode());
                        return;
                    }
                    latestVersion = findLatestRelease(JsonParser.parseString(response.body()).getAsJsonArray());
                    if (latestVersion == null) return;

                    if (isNewer(latestVersion, currentVersion)) {
                        logger.warning("A new version of DynamicTools is available: " + latestVersion + " (you are running " + currentVersion + ")");
                        logger.warning("Download it at " + DOWNLOAD_URL);
                        plugin.getAdminNotifications().addJoinNotice(MiniMessage.miniMessage().deserialize(
                                "<yellow>A new version is available: <green><latest></green> (you are running <red><current></red>). "
                                        + "<click:open_url:'" + DOWNLOAD_URL + "'><hover:show_text:'<gray>Open Modrinth'><aqua><u>Download it here</u></aqua></hover></click>",
                                Placeholder.unparsed("latest", latestVersion),
                                Placeholder.unparsed("current", currentVersion)));
                    } else {
                        logger.info("DynamicTools is up to date");
                    }
                })
                .exceptionally(e -> {
                    logger.warning("Update check failed: " + e.getMessage());
                    return null;
                });
    }

    // Modrinth returns versions newest first, so the first release is the latest
    private String findLatestRelease(JsonArray versions) {
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            if (version.get("version_type").getAsString().equals("release")) {
                return version.get("version_number").getAsString();
            }
        }
        return null;
    }

    // A pre-release (anything after a '-', like 1.2.0-Snapshot-1 or 1.2.0-RC-1) is older than the release it leads up to,
    // so a server on 1.2.0-Snapshot-1 is told about 1.2.0. Snapshots come before release candidates
    static boolean isNewer(String latest, String current) {
        int latestDash = latest.indexOf('-');
        int currentDash = current.indexOf('-');
        String latestCore = latestDash < 0 ? latest : latest.substring(0, latestDash);
        String currentCore = currentDash < 0 ? current : current.substring(0, currentDash);
        int coreCompare = compareNumbers(latestCore, currentCore);
        if (coreCompare != 0) {
            return coreCompare > 0;
        }
        if (latestDash < 0 || currentDash < 0) {
            // Only the one without a suffix can be newer
            return latestDash < 0 && currentDash >= 0;
        }
        // Two pre-releases of the same version: a release candidate is newer than any snapshot,
        // then the numbers decide, e.g. Snapshot-2 is newer than Snapshot-1
        String latestSuffix = latest.substring(latestDash);
        String currentSuffix = current.substring(currentDash);
        int stageCompare = Integer.compare(stage(latestSuffix), stage(currentSuffix));
        if (stageCompare != 0) {
            return stageCompare > 0;
        }
        return compareNumbers(latestSuffix, currentSuffix) > 0;
    }

    // Snapshots and alphas come before betas and release candidates
    private static int stage(String suffix) {
        String lower = suffix.toLowerCase(java.util.Locale.ROOT);
        if (lower.matches(".*(^|[-._])(rc|beta)([-._0-9].*|$)")) {
            return 1;
        }
        return 0;
    }

    private static int compareNumbers(String a, String b) {
        String[] aParts = a.split("[^0-9]+");
        String[] bParts = b.split("[^0-9]+");
        int length = Math.max(aParts.length, bParts.length);
        for (int i = 0; i < length; i++) {
            int x = i < aParts.length ? parse(aParts[i]) : 0;
            int y = i < bParts.length ? parse(bParts[i]) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    private static int parse(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public boolean isUpdateAvailable() {
        return latestVersion != null && isNewer(latestVersion, currentVersion);
    }

    public String getLatestVersion() {
        return latestVersion;
    }
}
