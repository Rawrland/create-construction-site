package dev.rawrland.constructionsite.compat;

import net.neoforged.fml.ModList;

/**
 * Which optional mods are installed. Read once, when the mod starts. Create Aeronautics (with
 * Simulated and Sable) is required since 0.2, so only its Offroad part is asked here; Dye Depot
 * adds paint colours.
 */
public final class Mods {

    /** True if Create Aeronautics' "Offroad" part is installed: wheel mounts and tires. */
    public static final boolean OFFROAD = ModList.get().isLoaded("offroad");

    /**
     * True if Dye Depot is installed: its 16 dyes are added to vanilla's DyeColor, and every painted
     * block of this mod comes in them too (add-dye-depot-colours, see ToolPaint.VERSIONS).
     */
    public static final boolean DYE_DEPOT = ModList.get().isLoaded("dye_depot");

    private Mods() {
    }
}
