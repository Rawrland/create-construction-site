package dev.rawrland.constructionsite.content.boom;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A telescopic boom as an item (add-telescopic-boom). It places like any block, with one extra
 * (owner, 11 November 2026), as the Dump Body grows by a layer: placed on the back or the front of
 * a 2 x 2 boom, it adds that whole slice of four blocks at once, so the boom stays 2 x 2. Only if
 * the boom may grow that long and every place of the slice is free. Sneaking places a single
 * block. A player who is not in creative needs enough blocks for the whole slice; with fewer, only
 * the one block is placed.
 */
public class TelescopicBoomItem extends BlockItem {

    public TelescopicBoomItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        Level level = context.getLevel();
        // Look at the boom we are placing against BEFORE placing: the first new block changes it.
        List<BlockPos> restOfSlice = null;
        if (!level.isClientSide) {
            BlockPos against = context.getClickedPos().relative(context.getClickedFace().getOpposite());
            restOfSlice = findRestOfSlice(context, BoomGroup.get(level, against), against);
        }

        InteractionResult result = super.place(context);
        if (!result.consumesAction() || restOfSlice == null || restOfSlice.isEmpty()) {
            return result;
        }
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        boolean creative = player != null && player.isCreative();
        // The first block is already placed and paid for. Only go on if there are enough for the rest.
        if (!creative && stack.getCount() < restOfSlice.size()) {
            return result;
        }
        BlockState state = level.getBlockState(context.getClickedPos());
        for (BlockPos pos : restOfSlice) {
            level.setBlock(pos, state, Block.UPDATE_ALL);
        }
        if (!creative) {
            stack.shrink(restOfSlice.size());
        }
        // The boom works itself out again on the next tick, with all four new blocks at once, and
        // keeps its shaft's corner (BoomGroup.regroup).
        return result;
    }

    /**
     * If this placement is on the back or the front of a 2 x 2 boom that may grow that long, the
     * other three places of the new slice (not the one being placed). Null for an ordinary placement.
     */
    @Nullable
    private List<BlockPos> findRestOfSlice(BlockPlaceContext context, @Nullable BoomGroup.Boom boom, BlockPos against) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown() || boom == null || boom.size() < 2
            || boom.length() >= BoomGroup.MAX_LENGTH_LARGE) {
            return null;
        }
        Level level = context.getLevel();
        if (level.getBlockState(against).getBlock() != getBlock()) {
            return null;
        }
        Direction face = context.getClickedFace();
        int corner = boom.cornerOf(against);
        if (corner < 0) {
            return null;
        }
        // On the back face of a back block, or the front face of a front block.
        int along;
        if (face == boom.facing().getOpposite() && boom.rear(corner).equals(against)) {
            along = -boom.length();
        } else if (face == boom.facing() && boom.front(corner).equals(against)) {
            along = 1;
        } else {
            return null;
        }
        BlockPos placing = context.getClickedPos();
        List<BlockPos> rest = new ArrayList<>();
        for (int other = 0; other < 4; other++) {
            BlockPos target = boom.front(other).relative(boom.facing(), along);
            if (target.equals(placing)) {
                continue;
            }
            if (!level.isLoaded(target) || !level.getBlockState(target).canBeReplaced()) {
                return null;
            }
            rest.add(target);
        }
        return rest;
    }
}
