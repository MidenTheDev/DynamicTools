package us.to.midensthings.dynamicTools.addons;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;

/***
 * Reads files from the jar a class is in. Addon class loaders look in DynamicTools first, so a plain getResource for
 * e.g. "config.yml" in an addon would find DynamicTools' own config.yml. This looks in the class's own jar first.
 */
public final class AddonResources {
    private AddonResources() {
    }

    /***
     * @param owner any class in the jar the file is in
     * @param path the file's path inside the jar, without a leading /
     * @return the file's contents, or null if it doesn't exist. Close it after reading.
     */
    public static InputStream open(Class<?> owner, String path) throws IOException {
        ClassLoader loader = owner.getClassLoader();
        URL url = loader instanceof URLClassLoader urlLoader ? urlLoader.findResource(path) : null;
        if (url == null) {
            url = loader.getResource(path);
        }
        if (url == null) {
            return null;
        }
        var connection = url.openConnection();
        // Jar connections are cached by default, which keeps the addon's jar open after it's unloaded
        connection.setUseCaches(false);
        return connection.getInputStream();
    }
}
