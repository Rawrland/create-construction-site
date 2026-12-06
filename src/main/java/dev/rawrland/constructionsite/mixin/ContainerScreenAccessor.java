package dev.rawrland.constructionsite.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Sets the slot a container screen counts as hovered. The creative colour picker sets it to the
 * colour under the mouse, so item list mods (JEI, EMI) and Ponder see that item, not the slot behind
 * the palette, without needing any change on their side (owner, 6 December 2026).
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {

    @Accessor("hoveredSlot")
    void create_construction_site$setHoveredSlot(Slot slot);
}
