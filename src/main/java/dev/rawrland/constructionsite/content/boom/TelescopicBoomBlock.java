package dev.rawrland.constructionsite.content.boom;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Telescopic Boom (add-telescopic-boom): one block of a boom's outer section. A row of them is one
 * boom (BoomGroup), with a shaft running through it.
 *
 * One shaft does both jobs, switched like a Clutch (owner, 11 November 2026, "approach A"):
 * rotation comes in at the back face of the rearmost block. Without redstone on that block it
 * moves the boom, out one way and in the other, and the blocks in front of it move out like the
 * blocks a Mechanical Piston pushes. With redstone it passes straight through the boom to the tip
 * (THROUGH), while the boom holds still.
 *
 * The double boom reaches twice its length, the triple boom three times.
 *
 * Four columns of boom blocks side by side in a square are one boom 2 x 2 wide (BoomGroup). Its
 * shaft runs through one of the four columns only (SHAFT): by default the bottom left one seen
 * from behind; the wrench on a back block moves it to that block's column (owner, 11 November 2026).
 *
 * Facing is the direction the boom extends: the way the player looks when placing it.
 */
public class TelescopicBoomBlock extends DirectionalKineticBlock implements EntityBlock {

    /**
     * Whether rotation passes on through the front face. Always for every block but the rearmost;
     * for the rearmost only while it gets redstone (otherwise its rotation drives the boom).
     */
    public static final BooleanProperty THROUGH = BooleanProperty.create("through");
    /** Whether the shaft runs through this block: always on a boom 1 wide, one column of a 2 x 2 boom. */
    public static final BooleanProperty SHAFT = BooleanProperty.create("shaft");

    /** How many sections: 2 for the double boom, 3 for the triple boom. */
    private final int sections;

    public TelescopicBoomBlock(int sections, Properties properties) {
        super(properties);
        this.sections = sections;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(THROUGH, true).setValue(SHAFT, true));
    }

    public int sections() {
        return sections;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(THROUGH, SHAFT);
    }

    /** Extends away from the player; placed against a boom of the same kind, it continues that boom. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState against = context.getLevel().getBlockState(
            context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        Direction facing = against.getBlock() == this
            && against.getValue(FACING).getAxis() == context.getClickedFace().getAxis()
            ? against.getValue(FACING) : context.getNearestLookingDirection();
        BlockState state = defaultBlockState().setValue(FACING, facing);
        return state.setValue(THROUGH, through(context.getLevel(), context.getClickedPos(), state));
    }

    /**
     * Whether a block at pos is the rearmost of its boom's column. A column longer than a boom is
     * cut into booms, so the back block of the front boom is rearmost too: rotation passing through
     * the boom behind then drives it.
     */
    public boolean isRearmost(BlockGetter level, BlockPos pos, BlockState state) {
        BoomGroup.Boom boom = BoomGroup.get(level, pos);
        if (boom != null) {
            int corner = boom.cornerOf(pos);
            return corner >= 0 && boom.rear(corner).equals(pos);
        }
        // Not placed yet: by the block behind it.
        Direction facing = state.getValue(FACING);
        BlockState behind = level.getBlockState(pos.relative(facing.getOpposite()));
        return behind.getBlock() != this || behind.getValue(FACING) != facing;
    }

    /** What THROUGH should be: always, except on a rearmost block while no back block gets redstone. */
    private boolean through(Level level, BlockPos pos, BlockState state) {
        return !isRearmost(level, pos, state) || level.hasNeighborSignal(pos);
    }

    /**
     * Redstone on a back block, or a block added or taken away, may switch THROUGH and SHAFT: the
     * boom's front block sets them for the whole boom.
     */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.isClientSide) {
            return;
        }
        BoomGroup.Boom boom = BoomGroup.get(level, pos);
        if (boom != null && level.getBlockEntity(boom.anchor()) instanceof TelescopicBoomBlockEntity anchor) {
            anchor.syncStates(boom);
            return;
        }
        boolean through = through(level, pos, state);
        if (through != state.getValue(THROUGH)) {
            KineticBlockEntity.switchToBlockState(level, pos, state.setValue(THROUGH, through));
        }
    }

    /** A full block (owner, 11 November 2026). */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    /** The front block draws the whole boom. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    // ------------------------------------------------------------- the pass-through shaft

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    /** The shaft, if it runs through this block: always in at the back; out at the front only while THROUGH. */
    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        if (!state.getValue(SHAFT)) {
            return false;
        }
        Direction facing = state.getValue(FACING);
        return face == facing.getOpposite() || face == facing && state.getValue(THROUGH);
    }

    /** Switching THROUGH changes the connections, so Create must look again. */
    @Override
    protected boolean areStatesKineticallyEquivalent(BlockState oldState, BlockState newState) {
        return super.areStatesKineticallyEquivalent(oldState, newState)
            && oldState.getValue(THROUGH) == newState.getValue(THROUGH)
            && oldState.getValue(SHAFT) == newState.getValue(SHAFT);
    }

    /**
     * The wrench does not turn a boom block (that would break the boom). On a back block of a 2 x 2
     * boom it moves the shaft to that block's column (owner, 11 November 2026: "you can switch it anytime").
     */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BoomGroup.Boom boom = BoomGroup.get(level, pos);
        if (boom == null || boom.size() < 2) {
            return InteractionResult.PASS;
        }
        int corner = boom.cornerOf(pos);
        if (corner < 0 || !boom.rear(corner).equals(pos)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(boom.anchor()) instanceof TelescopicBoomBlockEntity anchor) {
            anchor.moveShaft(boom, corner);
            IWrenchable.playRotateSound(level, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * Wrench, sneak and right-click: on a 2 x 2 boom, picks up the whole slice the clicked block is
     * in (its four blocks) into the player's inventory, so the boom stays 2 x 2 (owner, 11 November
     * 2026), like the Dump Body's layers. On a boom 1 wide, Create's usual: just the one block.
     */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BoomGroup.Boom boom = BoomGroup.get(level, pos);
        int corner = boom == null ? -1 : boom.cornerOf(pos);
        if (boom == null || boom.size() < 2 || corner < 0) {
            return super.onSneakWrenched(state, context);
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // Work out the slice first: removing its first block already breaks up the 2 x 2 boom.
        BlockPos clickedFront = boom.front(corner);
        int back = Math.abs(clickedFront.getX() - pos.getX() + clickedFront.getY() - pos.getY()
            + clickedFront.getZ() - pos.getZ());
        List<BlockPos> slice = new ArrayList<>();
        for (int other = 0; other < 4; other++) {
            slice.add(boom.front(other).relative(boom.facing(), -back));
        }
        Player player = context.getPlayer();
        boolean giveItems = player != null && !player.isCreative();
        for (BlockPos at : slice) {
            BlockState there = level.getBlockState(at);
            if (there.getBlock() != this) {
                continue;
            }
            if (giveItems) {
                player.getInventory().placeItemBackInInventory(new ItemStack(this));
            }
            level.destroyBlock(at, false);
        }
        IWrenchable.playRemoveSound(level, pos);
        return InteractionResult.SUCCESS;
    }

    // ------------------------------------------------------------- block entity

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModBlockEntities.TELESCOPIC_BOOM.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlockEntities.TELESCOPIC_BOOM.get()) {
            return null;
        }
        return (l, p, s, blockEntity) -> ((TelescopicBoomBlockEntity) blockEntity).tick();
    }

    /**
     * Breaking a boom block while it is out first puts the moving blocks down and takes the
     * extension away, like breaking a piston; then the blocks left work out their booms again.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && newState.getBlock() != state.getBlock()) {
            if (level.getBlockEntity(pos) instanceof TelescopicBoomBlockEntity removed) {
                BoomGroup.Boom boom = removed.group();
                if (boom != null) {
                    // Its boom pulls in now, with the layout it had, and works itself out again next tick.
                    if (level.getBlockEntity(boom.anchor()) instanceof TelescopicBoomBlockEntity anchor && anchor.isOut()) {
                        anchor.collapse();
                    }
                    int shaft = boom.size() >= 2 && boom.anchor().equals(pos) ? removed.shaftCorner() : -1;
                    for (BlockPos block : boom.blocks()) {
                        if (!block.equals(pos) && level.getBlockEntity(block) instanceof TelescopicBoomBlockEntity member) {
                            if (shaft >= 0) {
                                member.rememberShaft(shaft);
                            } else {
                                member.markRegroup();
                            }
                        }
                    }
                } else if (removed.isOut()) {
                    removed.collapse();
                }
            }
            BoomGroup.markAround(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** A boom block placed: the boom blocks around it work out their booms again (next tick, all at once). */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && oldState.getBlock() != state.getBlock()) {
            BoomGroup.markAround(level, pos);
        }
    }
}
