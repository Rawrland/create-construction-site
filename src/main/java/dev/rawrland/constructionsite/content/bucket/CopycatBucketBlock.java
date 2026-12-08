package dev.rawrland.constructionsite.content.bucket;

import com.mojang.serialization.MapCodec;
import dev.rawrland.constructionsite.content.tool.CopycatRules;
import dev.rawrland.constructionsite.content.tool.CopycatToolBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The Copycat Excavator Bucket: works like the bare one and takes the look of another block (see {@link CopycatRules}). */
public class CopycatBucketBlock extends ExcavatorBucketBlock implements CopycatToolBlock {

    public static final MapCodec<CopycatBucketBlock> CODEC = simpleCodec(CopycatBucketBlock::new);

    public CopycatBucketBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        return CopycatRules.useItem(super.useItemOn(stack, state, level, pos, player, hand, hitResult), stack, level, pos, player);
    }

    /** Takes the look off; without a look, the usual switch to the door bucket and back. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return CopycatRules.wrench(context.getLevel(), context.getClickedPos(), context.getPlayer())
            ? InteractionResult.SUCCESS : super.onWrenched(state, context);
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        CopycatRules.beforeBreaking(context.getLevel(), context.getClickedPos(), context.getPlayer());
        return super.onSneakWrenched(state, context);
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

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        CopycatRules.placedBy(level, pos, this, placer);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        CopycatRules.tick(level, pos);
    }
}
