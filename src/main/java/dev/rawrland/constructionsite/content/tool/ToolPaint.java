package dev.rawrland.constructionsite.content.tool;

import dev.rawrland.constructionsite.compat.Mods;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;

/**
 * The paint of the mod's tools and metal blocks: bare metal, or one of the 16 dye colours (and,
 * with Dye Depot installed, its 16 more).
 * Each version is its own block, like Create's seats: the bare one keeps the plain id
 * ("excavator_bucket"), a painted one has the colour in front ("yellow_excavator_bucket").
 */
public final class ToolPaint {

    /**
     * Dye Depot's colours, in its own order (add-dye-depot-colours, owner, 6 December 2026). Dye Depot
     * adds them to vanilla's DyeColor enum, so with it installed they are found by name; this mod
     * never names Dye Depot's own classes. Keep in step with tools/resources/paint_dyes.py.
     */
    private static final List<String> DYE_DEPOT = List.of(
        "MAROON", "ROSE", "CORAL", "INDIGO", "NAVY", "SLATE", "OLIVE", "AMBER",
        "BEIGE", "TEAL", "MINT", "AQUA", "VERDANT", "FOREST", "GINGER", "TAN");

    /**
     * Every version, in the order of the creative tab: bare (null) first, then the colours like
     * vanilla's wool, then Dye Depot's if it is installed. Each version is its own block, so the
     * blocks of Dye Depot's colours only exist with Dye Depot (a server and its players need the
     * same mods anyway).
     */
    public static final List<DyeColor> VERSIONS = Collections.unmodifiableList(versions());

    private static List<DyeColor> versions() {
        List<DyeColor> versions = new ArrayList<>(Arrays.asList(
            null,
            DyeColor.WHITE, DyeColor.LIGHT_GRAY, DyeColor.GRAY, DyeColor.BLACK,
            DyeColor.BROWN, DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW,
            DyeColor.LIME, DyeColor.GREEN, DyeColor.CYAN, DyeColor.LIGHT_BLUE,
            DyeColor.BLUE, DyeColor.PURPLE, DyeColor.MAGENTA, DyeColor.PINK));
        if (Mods.DYE_DEPOT) {
            for (String name : DYE_DEPOT) {
                try {
                    versions.add(DyeColor.valueOf(name));
                } catch (IllegalArgumentException missing) {
                    // A Dye Depot version without this colour: leave it out rather than fail.
                }
            }
        }
        return versions;
    }

    /** In front of the id of a tool's copycat version ("copycat_excavator_bucket"), as in Create (add-copycat-tools). */
    public static final String COPYCAT_PREFIX = "copycat_";

    private static final Map<Block, Optional<DyeColor>> COLOURS = new ConcurrentHashMap<>();

    private ToolPaint() {
    }

    /** The id of one version: the colour in front, or the plain name for bare metal. */
    public static String id(@Nullable DyeColor colour, String name) {
        return colour == null ? name : colour.getSerializedName() + "_" + name;
    }

    /** The colour of a block of this mod, read from its id. Null for bare metal. */
    @Nullable
    public static DyeColor of(Block block) {
        return COLOURS.computeIfAbsent(block, b -> {
            String path = BuiltInRegistries.BLOCK.getKey(b).getPath();
            DyeColor found = null;
            for (DyeColor colour : DyeColor.values()) {
                // "light_gray_" is longer than "gray_", so the longest match wins.
                String prefix = colour.getSerializedName() + "_";
                if (path.startsWith(prefix) && (found == null || prefix.length() > found.getSerializedName().length() + 1)) {
                    found = colour;
                }
            }
            return Optional.ofNullable(found);
        }).orElse(null);
    }
}
