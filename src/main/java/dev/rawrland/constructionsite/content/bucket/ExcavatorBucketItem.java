package dev.rawrland.constructionsite.content.bucket;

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

import java.util.ArrayList;
import java.util.List;

/**
 * The bucket as an item. It places like any block, with one extra: placed on
 * any side of a joined bucket, it fills the whole row of blocks on that side at
 * once, the way Create's vaults and tanks grow: wider on the ends, higher on top,
 * deeper at the back or the front (owner, 12 December 2026; before, only the ends).
 * Sneaking places a single block.
 */
public class ExcavatorBucketItem extends BlockItem {

    public ExcavatorBucketItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        // Look at the bucket we are placing against BEFORE placing: the new block
        // makes it fall apart for a moment, and then its size can no longer be read.
        List<BlockPos> restOfSlice = context.getLevel().isClientSide ? null : findRestOfSlice(context);
        Direction facing = null;
        if (restOfSlice != null) {
            BlockPos against = context.getClickedPos().relative(context.getClickedFace().getOpposite());
            facing = context.getLevel().getBlockState(against).getValue(ExcavatorBucketBlock.FACING);
        }

        InteractionResult result = super.place(context);
        if (!result.consumesAction() || restOfSlice == null || restOfSlice.isEmpty()) {
            return result;
        }

        Level level = context.getLevel();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        boolean creative = player != null && player.isCreative();
        // The first block is already placed and paid for. Only go on if there are enough for the rest.
        if (!creative && stack.getCount() < restOfSlice.size()) {
            return result;
        }
        BlockState state = getBlock().defaultBlockState().setValue(ExcavatorBucketBlock.FACING, facing);
        // Join once, when the whole row is there, instead of once per block.
        BucketGroup.suppressRegroup = true;
        try {
            for (BlockPos pos : restOfSlice) {
                level.setBlock(pos, state, Block.UPDATE_ALL);
            }
        } finally {
            BucketGroup.suppressRegroup = false;
        }
        BucketGroup.regroup(level, context.getClickedPos());
        if (!creative) {
            stack.shrink(restOfSlice.size());
        }
        return result;
    }

    /**
     * If this placement is on a side of a joined bucket that may still grow that way,
     * returns the other positions of the new row (not the one being placed).
     * Returns null if this is an ordinary placement.
     */
    private List<BlockPos> findRestOfSlice(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) {
            return null;
        }
        Level level = context.getLevel();
        Direction face = context.getClickedFace();
        BlockPos placing = context.getClickedPos();
        BlockPos against = placing.relative(face.getOpposite());
        if (!(level.getBlockEntity(against) instanceof ExcavatorBucketBlockEntity bucket) || !bucket.isJoined()
            // Only the same colour joins, so a slice of another colour would not become part of it.
            || level.getBlockState(against).getBlock() != getBlock()) {
            return null;
        }

        // The bucket one block bigger toward the clicked side: wider, higher or deeper.
        BucketGroup.Axes axes = BucketGroup.axes(bucket.getBlockState());
        int height = bucket.getGroupHeight() + (face.getAxis() == axes.up().getAxis() ? 1 : 0);
        int depth = bucket.getGroupDepth() + (face.getAxis() == axes.back().getAxis() ? 1 : 0);
        int width = bucket.getGroupWidth() + (face.getAxis() == axes.right().getAxis() ? 1 : 0);
        if (!BucketGroup.isAllowedSize(height, depth, width)) {
            return null;
        }

        // The new row is the bucket's outer layer on the clicked side, moved one block outward.
        List<BlockPos> members = bucket.getGroupPositions();
        int outermost = Integer.MIN_VALUE;
        for (BlockPos member : members) {
            outermost = Math.max(outermost, BucketGroup.along(member, face));
        }
        List<BlockPos> rest = new ArrayList<>();
        for (BlockPos member : members) {
            if (BucketGroup.along(member, face) != outermost) {
                continue;
            }
            BlockPos target = member.relative(face);
            if (target.equals(placing)) {
                continue;
            }
            if (!level.getBlockState(target).canBeReplaced()) {
                return null;
            }
            rest.add(target);
        }
        return rest;
    }
}
