package us.to.midensthings.dynamicTools.resourcepack;

import us.to.midensthings.dynamicTools.DynamicTools;
import us.to.midensthings.dynamicTools.addons.AddonResources;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Level;

/***
 * Reads the PNG textures part types and tool types are drawn from.
 * Textures should be grayscale: the generator recolors the darkest pixels with a material's dark color and the
 * lightest with its light color. Use 16x16 textures, like vanilla items.
 */
public final class Textures {
    private static final DynamicTools plugin = DynamicTools.getPlugin(DynamicTools.class);

    private Textures() {
    }

    /***
     * Reads a texture from the jar a class is in, e.g. an addon's jar:
     * <pre>Textures.read(MyAddon.class, "textures/hammer_head.png")</pre>
     * @param owner any class in the jar the texture is in
     * @param path the texture's path inside the jar, without a leading /
     * @return the texture, or null (with a warning) if it doesn't exist or isn't a valid image
     */
    public static BufferedImage read(Class<?> owner, String path) {
        try (InputStream in = AddonResources.open(owner, path)) {
            if (in == null) {
                plugin.getLogger().warning("Could not find the texture " + path + " in the jar of " + owner.getName());
                return null;
            }
            BufferedImage image = ImageIO.read(in);
            if (image == null) {
                plugin.getLogger().warning("The texture " + path + " in the jar of " + owner.getName() + " isn't a valid image");
            }
            return image;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read the texture " + path + " in the jar of " + owner.getName(), e);
            return null;
        }
    }

    /***
     * Reads one of DynamicTools' own textures, for the built-in part and tool types.
     * @return the texture, or null if it doesn't exist
     */
    public static BufferedImage builtIn(String path) {
        try (InputStream in = plugin.getResource(path)) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read the texture " + path, e);
            return null;
        }
    }
}
