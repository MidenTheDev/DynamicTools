package us.to.midensthings.dynamicTools.gui;

import org.bukkit.entity.Player;

import java.util.Objects;

/***
 * A Part Crafter or Part Assembler with its own options, which can be opened with /dt open &lt;id&gt; [player] once registered
 * with plugin.getWorkstationRegistry().register. That lets a custom block from ItemsAdder or CraftEngine open it with a
 * command, the same way the Part Crafter and Part Assembler blocks do:
 * <pre>
 * plugin.getWorkstationRegistry().register(Workstation.partAssembler("tool_forge", WorkstationOptions.builder()
 *         .title("Tool Forge")
 *         .materials("iron", "gold", "copper", "netherite")
 *         .build()));
 * </pre>
 * @param id the ID used in /dt open. Only lowercase letters, numbers and _.
 * @param kind whether it's a Part Crafter or a Part Assembler
 * @param options what it accepts and its title
 */
public record Workstation(String id, Kind kind, WorkstationOptions options) {

    public enum Kind {
        /***
         * Crafts parts from materials, like the Part Crafter
         */
        PART_CRAFTER,
        /***
         * Assembles parts into tools, like the Part Assembler
         */
        PART_ASSEMBLER
    }

    public Workstation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(options, "options");
    }

    public static Workstation partCrafter(String id, WorkstationOptions options) {
        return new Workstation(id, Kind.PART_CRAFTER, options);
    }

    public static Workstation partAssembler(String id, WorkstationOptions options) {
        return new Workstation(id, Kind.PART_ASSEMBLER, options);
    }

    /***
     * @return a new GUI of this workstation for the player. Each player gets their own GUI.
     */
    public DynamicToolsGui createGui(Player player) {
        return switch (kind) {
            case PART_CRAFTER -> new PartCrafter(player, options);
            case PART_ASSEMBLER -> new PartAssembler(player, options);
        };
    }

    /***
     * Opens a new GUI of this workstation for the player. On Folia, call this on the player's thread.
     */
    public void open(Player player) {
        createGui(player).open(player);
    }
}
