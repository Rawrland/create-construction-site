package dev.rawrland.constructionsite.registry;

import dev.rawrland.constructionsite.content.tool.ToolPaint;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

/** The items of a {@link PaintedBlocks}, in the same order. */
public final class PaintedItems<T extends Item> {

    private final List<DeferredItem<T>> versions;

    PaintedItems(List<DeferredItem<T>> versions) {
        this.versions = List.copyOf(versions);
    }

    public DeferredItem<T> bare() {
        return versions.get(0);
    }

    public DeferredItem<T> get(@Nullable DyeColor colour) {
        return versions.get(ToolPaint.VERSIONS.indexOf(colour));
    }

    /** The copycat version (add-copycat-tools). Only for tools that have one. */
    public DeferredItem<T> copycat() {
        return versions.getLast();
    }

    public List<DeferredItem<T>> all() {
        return versions;
    }

    /** Every version as the creative menu shows them: bare, copycat (if there is one), then the colours (owner, 7 December 2026). */
    public List<DeferredItem<T>> pickerOrder() {
        List<DeferredItem<T>> order = new ArrayList<>(versions);
        if (order.getLast().getId().getPath().startsWith(ToolPaint.COPYCAT_PREFIX)) {
            order.add(1, order.removeLast());
        }
        return order;
    }

    /** The registered items. Only call once registration is done. */
    public Item[] items() {
        return versions.stream().map(DeferredItem::get).toArray(Item[]::new);
    }
}
