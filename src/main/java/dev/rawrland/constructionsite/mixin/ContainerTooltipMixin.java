package dev.rawrland.constructionsite.mixin;

import dev.rawrland.constructionsite.client.CreativeColourPicker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the creative colour picker is open, the slot under it builds no tooltip at all. Hiding the
 * drawn tooltip was not enough: building it told Ponder that slot's item was hovered, so Ponder kept
 * switching between it and the colour under the mouse, and holding W only worked on the bare one
 * (owner, 6 December 2026).
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerTooltipMixin {

    @Inject(method = "renderTooltip(Lnet/minecraft/client/gui/GuiGraphics;II)V", at = @At("HEAD"), cancellable = true)
    private void create_construction_site$noTooltipUnderPicker(GuiGraphics graphics, int x, int y, CallbackInfo ci) {
        if (CreativeColourPicker.isOpenOn(this)) {
            ci.cancel();
        }
    }
}
