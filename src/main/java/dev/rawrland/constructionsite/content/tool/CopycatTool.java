package dev.rawrland.constructionsite.content.tool;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A tool's block entity that can carry a copied look. A joined tool has one look and one used block,
 * however many blocks it is made of.
 */
public interface CopycatTool {

    /** This block's own part of the look. */
    CopycatLook look();

    /** Every block of the joined tool, this one included. */
    List<? extends CopycatTool> lookMembers();

    /** How many blocks the joined tool has. When tools become one, the biggest one's look stays. */
    int lookSize();

    /** Saves this block and sends it to the players. */
    void lookChanged();

    /** Sets look and used block of this one block. */
    default void setLook(@Nullable BlockState state, ItemStack used) {
        CopycatLook look = look();
        if (look.state == state && ItemStack.matches(look.used, used)) {
            return;
        }
        look.state = state;
        look.used = used;
        lookChanged();
    }

    /** Gives the whole tool a look. The used block is kept by this block. */
    default void applyLook(BlockState state, ItemStack used) {
        for (CopycatTool member : lookMembers()) {
            member.setLook(state, member == this ? used : ItemStack.EMPTY);
        }
    }

    /** Changes only how the look is turned, on the whole tool. */
    default void turnLook(BlockState state) {
        for (CopycatTool member : lookMembers()) {
            member.setLook(state, member.look().used);
        }
    }

    /** Takes the look off the whole tool and returns the block used for it. */
    default List<ItemStack> clearLook() {
        List<ItemStack> used = new ArrayList<>();
        for (CopycatTool member : lookMembers()) {
            if (!member.look().used.isEmpty()) {
                used.add(member.look().used);
            }
            member.setLook(null, ItemStack.EMPTY);
        }
        return used;
    }
}
