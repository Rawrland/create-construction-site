package dev.rawrland.constructionsite.client.ponder;

import dev.rawrland.constructionsite.CreateConstructionSite;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Finds the bare version of one of this mod's painted items ("red_auto_hook" to "auto_hook"),
 * for Ponder (PonderUIMixin): pondering a painted block opens the bare block's Ponder, with its
 * groups (owner, 29 November 2026).
 */
public final class PaintedPonder {

    /** The colour names, longest first, so "light_gray_" is tried before "gray_"; and the copycat version's prefix. */
    private static final List<String> PREFIXES = java.util.stream.Stream.concat(
            java.util.stream.Stream.of(dev.rawrland.constructionsite.content.tool.ToolPaint.COPYCAT_PREFIX),
            Arrays.stream(DyeColor.values()).map(colour -> colour.getSerializedName() + "_"))
        .sorted(Comparator.comparingInt(String::length).reversed())
        .toList();

    private PaintedPonder() {
    }

    /** The bare version's stack if this is one of the mod's painted items; otherwise the stack itself. */
    public static ItemStack bare(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return stack;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!CreateConstructionSite.MODID.equals(id.getNamespace())) {
            return stack;
        }
        for (String prefix : PREFIXES) {
            if (id.getPath().startsWith(prefix)) {
                ResourceLocation bareId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath().substring(prefix.length()));
                Item bare = BuiltInRegistries.ITEM.get(bareId);
                return bare == Items.AIR ? stack : new ItemStack(bare);
            }
        }
        return stack;
    }
}
