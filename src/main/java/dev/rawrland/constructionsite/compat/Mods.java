package dev.rawrland.constructionsite.compat;

import net.neoforged.fml.ModList;

/**
 * Which optional mods are installed. Read once, when the mod starts. Create Aeronautics (with
 * Simulated and Sable) is required since 0.2, so only its Offroad part is asked here.
 */
public final class Mods {

    /** True if Create Aeronautics' "Offroad" part is installed: wheel mounts and tires. */
    public static final boolean OFFROAD = ModList.get().isLoaded("offroad");

    private Mods() {
    }
}
