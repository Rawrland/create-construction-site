package dev.rawrland.constructionsite.client;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.lwjgl.glfw.GLFW;

/**
 * Client-only options, each player for themselves (config/create_construction_site-client.toml, also
 * on the mod's config screen). Names on that screen come from the language file, like the common
 * config's.
 */
public final class ClientConfig {

    /** The mouse button that opens the creative colour picker. */
    public enum PickerButton {
        RIGHT(GLFW.GLFW_MOUSE_BUTTON_RIGHT),
        LEFT(GLFW.GLFW_MOUSE_BUTTON_LEFT),
        MIDDLE(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);

        final int glfw;

        PickerButton(int glfw) {
            this.glfw = glfw;
        }
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** Right click by default (owner, 6 December 2026: "keep right click but have it configureable"). */
    public static final ModConfigSpec.EnumValue<PickerButton> COLOUR_PICKER_BUTTON = BUILDER
        .comment("The mouse button that opens the colour picker on a painted tool or block in the creative menu.")
        .defineEnum("colourPickerButton", PickerButton.RIGHT);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
