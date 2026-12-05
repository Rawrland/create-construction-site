package dev.rawrland.constructionsite.content.boom;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;

/**
 * The part of a telescopic boom that is out, while the boom stands still (add-telescopic-boom).
 * Like the poles of Create's Mechanical Piston: one block per extended block, so the extended boom
 * can be hit, stood on and walked into, and on a Create Aeronautics vehicle it is part of the
 * vehicle. It has no item and drops nothing; the boom's front block draws it.
 *
 * It carries the boom's shaft on to the tip (SHAFT: on a 2 x 2 boom only in the shaft's column).
 *
 * Breaking one pulls the boom back in at once; whatever it carried stays where it is. In a section
 * that is its own physics body, the section's other extension blocks go too, and what is left on
 * the tip comes loose (owner, 29 November 2026: breaking the section did nothing).
 *
 * SIZE is the section showing in this block: 12 or 14 pixels across, or 16 (a full block) on a
 * 2 x 2 boom. (13 and 15 are left from earlier widths.)
 */
public class BoomExtensionBlock extends DirectionalKineticBlock implements EntityBlock, BlockSubLevelCollisionShape {

    public static final IntegerProperty SIZE = IntegerProperty.create("size", 12, 16);
    public static final BooleanProperty SHAFT = TelescopicBoomBlock.SHAFT;
    /**
     * In a section that is its own physics body: this block is (partly) still inside the boom. It
     * then has no physics collision, so the section does not rub on its own boom (owner, 30 November
     * 2026: the section lagged behind while retracting). It keeps its weight and you can still
     * stand on it.
     */
    public static final BooleanProperty INSIDE = BooleanProperty.create("inside");
    /**
     * The front block of a section's tip (not of a Triple boom's middle section). Its outline sticks
     * out a hair at the front, so a click on a front face shared with the middle section always hits
     * the tip, and what is placed there joins the tip (owner, 30 November 2026: "a gamble to which
     * physics object they are added").
     */
    public static final BooleanProperty TIP = BooleanProperty.create("tip");
    private static final double AIM = 0.01;
    /** Tip outlines by facing and size. */
    private static final VoxelShape[][] TIP_SHAPES = new VoxelShape[6][5];

    /** Shapes by axis (x, y, z) and size (12 to 16). */
    private static final VoxelShape[][] SHAPES = new VoxelShape[3][5];

    static {
        for (int size = 12; size <= 16; size++) {
            double lo = (16 - size) / 2.0;
            double hi = 16 - lo;
            SHAPES[0][size - 12] = Block.box(0, lo, lo, 16, hi, hi);
            SHAPES[1][size - 12] = Block.box(lo, 0, lo, hi, 16, hi);
            SHAPES[2][size - 12] = Block.box(lo, lo, 0, hi, hi, 16);
            for (Direction facing : Direction.values()) {
                double[] min = {lo / 16, lo / 16, lo / 16};
                double[] max = {hi / 16, hi / 16, hi / 16};
                int axis = facing.getAxis().ordinal();
                min[axis] = 0;
                max[axis] = 1;
                if (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                    max[axis] += AIM;
                } else {
                    min[axis] -= AIM;
                }
                TIP_SHAPES[facing.ordinal()][size - 12] = Shapes.box(min[0], min[1], min[2], max[0], max[1], max[2]);
            }
        }
    }

    /** While a boom takes its own extension blocks away, their removal must not count as broken. */
    static boolean clearing;

    public BoomExtensionBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SIZE, 14).setValue(SHAFT, true).setValue(INSIDE, false).setValue(TIP, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIZE, SHAFT, INSIDE, TIP);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(TIP)) {
            return TIP_SHAPES[state.getValue(FACING).ordinal()][state.getValue(SIZE) - 12];
        }
        return SHAPES[state.getValue(FACING).getAxis().ordinal()][state.getValue(SIZE) - 12];
    }

    /** What you bump into: the section itself, without the tip's aiming hair. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).getAxis().ordinal()][state.getValue(SIZE) - 12];
    }

    /** Physics shape (Create Aeronautics): none while inside the boom. */
    @Override
    public VoxelShape getSubLevelCollisionShape(BlockGetter level, BlockState state) {
        return state.getValue(INSIDE) ? Shapes.empty()
            : SHAPES[state.getValue(FACING).getAxis().ordinal()][state.getValue(SIZE) - 12];
    }

    /** Drawn by the boom's front block. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return state.getValue(SHAFT) && face.getAxis() == state.getValue(FACING).getAxis();
    }

    /** Not turned by the wrench. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    /** Picking it gives the boom it belongs to. */
    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        TelescopicBoomBlockEntity boom = findBoom(level, pos, state);
        return boom == null ? ItemStack.EMPTY : new ItemStack(boom.getBlockState().getBlock());
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !clearing && newState.getBlock() != this) {
            TelescopicBoomBlockEntity boom = findBoom(level, pos, state);
            if (boom != null) {
                boom.onExtensionBroken();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModBlockEntities.BOOM_EXTENSION.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.BOOM_EXTENSION.get()) {
            return null;
        }
        return (l, p, s, blockEntity) -> ((BoomExtensionBlockEntity) blockEntity).tick();
    }

    /**
     * The boom this block is part of: back along its facing, past other extension blocks, to the
     * front block of its column, and from there to the boom's anchor (another column's, on a
     * 2 x 2 boom).
     */
    static TelescopicBoomBlockEntity findBoom(BlockGetter level, BlockPos pos, BlockState state) {
        // In a section that is its own physics body: the boom it was made for.
        if (level.getBlockEntity(pos) instanceof BoomExtensionBlockEntity extension && extension.boom() != null) {
            return level.getBlockEntity(extension.boom()) instanceof TelescopicBoomBlockEntity boom ? boom : null;
        }
        Direction facing = state.getValue(FACING);
        for (int back = 1; back <= BoomGroup.MAX_LENGTH_LARGE * 2 + 1; back++) {
            BlockPos at = pos.relative(facing, -back);
            BlockState there = level.getBlockState(at);
            if (there.getBlock() instanceof BoomExtensionBlock && there.getValue(FACING) == facing) {
                continue;
            }
            if (there.getBlock() instanceof TelescopicBoomBlock && there.getValue(TelescopicBoomBlock.FACING) == facing) {
                BoomGroup.Boom group = BoomGroup.get(level, at);
                BlockPos anchor = group == null ? at : group.anchor();
                return level.getBlockEntity(anchor) instanceof TelescopicBoomBlockEntity boom ? boom : null;
            }
            return null;
        }
        return null;
    }
}
