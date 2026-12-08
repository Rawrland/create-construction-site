package dev.rawrland.constructionsite.content.tool;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What one block of a tool keeps about its copied look (add-copycat-tools). Empty, and nothing is saved,
 * on tools that are no copycat. Changed only through {@link CopycatTool} and {@link CopycatRules}.
 */
public final class CopycatLook {

    private static final String TAG_COPIED_BLOCK = "CopiedBlock";
    private static final String TAG_COPIED_ITEM = "CopiedItem";

    /** The block the tool looks like, the same on all its blocks. Null without a look. */
    @Nullable
    BlockState state;

    /** The one block used up for the look. Kept by one block of the tool only, so it can never come back twice. */
    ItemStack used = ItemStack.EMPTY;

    /** Not saved: used blocks left over when tools with looks became one. Handed out a tick later. */
    final List<ItemStack> spare = new ArrayList<>();

    /** Not saved: who placed this block, for a moment. */
    @Nullable
    UUID placedBy;

    /** The block the tool looks like, or null. */
    @Nullable
    public BlockState state() {
        return state;
    }

    public void write(CompoundTag tag, HolderLookup.Provider registries) {
        if (state != null) {
            tag.put(TAG_COPIED_BLOCK, NbtUtils.writeBlockState(state));
            if (!used.isEmpty()) {
                tag.put(TAG_COPIED_ITEM, used.saveOptional(registries));
            }
        }
    }

    public void read(CompoundTag tag, HolderLookup.Provider registries) {
        state = null;
        used = ItemStack.EMPTY;
        if (tag.contains(TAG_COPIED_BLOCK, Tag.TAG_COMPOUND)) {
            BlockState copied = NbtUtils.readBlockState(
                registries.lookupOrThrow(Registries.BLOCK), tag.getCompound(TAG_COPIED_BLOCK));
            // Air: the copied block's mod is gone. Then the tool has no look any more.
            if (!copied.isAir()) {
                state = copied;
                used = ItemStack.parseOptional(registries, tag.getCompound(TAG_COPIED_ITEM));
            }
        }
    }
}
