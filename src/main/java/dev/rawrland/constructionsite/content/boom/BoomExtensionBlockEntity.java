package dev.rawrland.constructionsite.content.boom;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** An extension block's part in Create's rotation network: a piece of the pass-through shaft. */
public class BoomExtensionBlockEntity extends KineticBlockEntity {

    public BoomExtensionBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BOOM_EXTENSION.get(), pos, state);
    }
}
