package dev.rawrland.constructionsite.content.console;

import com.mojang.serialization.MapCodec;
import dev.rawrland.constructionsite.content.tool.CopycatRules;
import dev.rawrland.constructionsite.content.tool.CopycatToolBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Copycat Operator Console: works like the bare one and takes the look of another block (see {@link CopycatRules}). The
 * look is part of the block model (CopycatPartsModel).
 */
public class CopycatConsoleBlock extends OperatorConsoleBlock implements CopycatToolBlock {

    public static final MapCodec<CopycatConsoleBlock> CODEC = simpleCodec(CopycatConsoleBlock::new);

    public CopycatConsoleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    /** A block copies its look, the wrench takes it off; anything else does what it does on the bare one. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return CopycatRules.useItemOrWrench(super.useItemOn(stack, state, level, pos, player, hand, hitResult), stack, level, pos, player);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        CopycatRules.beforeBreaking(level, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        CopycatRules.onRemove(state, level, pos, newState, movedByPiston);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
