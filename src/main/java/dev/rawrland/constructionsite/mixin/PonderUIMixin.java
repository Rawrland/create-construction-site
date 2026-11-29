package dev.rawrland.constructionsite.mixin;

import dev.rawrland.constructionsite.client.ponder.PaintedPonder;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Pondering a painted block of this mod opens the bare one's Ponder (owner, 29 November 2026): the
 * same scenes, and with the bare block's groups, so you can move on to the other blocks of the
 * group. The painted versions themselves stay out of the groups. Only touches this mod's painted
 * items (PaintedPonder); every other item opens as before.
 */
@Mixin(value = PonderUI.class, remap = false)
public abstract class PonderUIMixin {

    @ModifyVariable(method = "of(Lnet/minecraft/world/item/ItemStack;)Lnet/createmod/ponder/foundation/ui/PonderUI;",
        at = @At("HEAD"), argsOnly = true)
    private static ItemStack create_construction_site$bareVersion(ItemStack stack) {
        return PaintedPonder.bare(stack);
    }
}
