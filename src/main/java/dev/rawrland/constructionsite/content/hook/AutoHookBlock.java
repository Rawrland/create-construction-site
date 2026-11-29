package dev.rawrland.constructionsite.content.hook;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.foundation.block.IBE;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import dev.simulated_team.simulated.content.blocks.rope.RopeHolderBlock;
import dev.simulated_team.simulated.index.SimTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;

/**
 * The Release Hook (add-auto-hook; id auto_hook, called Auto Hook until 28 November 2026): a remote-release crane hook, after a real mobile crane hook block
 * (owner, 27 November 2026). A brass block with striped cheeks and a flat top, where a rope is
 * tied; under it a bolt (owner, 28 November 2026): a dark steel housing with two jaws, the ring's
 * top sits in the slot between them and a pin shoots across through the ring. FACING is the side
 * with the lamp, the way the pin shoots out.
 *
 * The hook hangs on its rope as its own small physics body, which the player builds (the hook with
 * a weight block or two, and the Physics Assembler). While it gets a redstone signal and its slot
 * reaches a Lifting Eye on another body, it latches: the eye's body hangs from the hook. When the
 * signal goes off it lets go.
 *
 * Tying a rope needs nothing here: the Rope Coupling ties to any block entity with Simulated's rope
 * end. RopeHolderBlock keeps the rope tied when the hook is assembled into a physics body, and
 * shears cut it (useItemOn).
 *
 * In a physics body the hook collides without a shaft down the middle of its top, where the rope
 * runs to the point it pulls from (AutoHookBlockEntity.ROPE_HEIGHT, inside the block): the rope is
 * a physics object itself and would otherwise rub on, or start inside, the hook it is tied to. A
 * hook with a block on one side span on its rope (owner's game test, 29 November 2026). Simulated's
 * Rope Connector does the same: its physics shape is only its base plate.
 */
public class AutoHookBlock extends HorizontalDirectionalBlock implements IBE<AutoHookBlockEntity>, RopeHolderBlock<AutoHookBlockEntity>, BlockSubLevelCollisionShape {

    /** The block's id must not decide the codec: each hook keeps its own (bolt or J-hook). */
    private final MapCodec<AutoHookBlock> codec;

    /** The bolt: shot across the slot (and the lamp lit) while the hook holds an eye; on the Crane Hook the latch. */
    public static final BooleanProperty LATCHED = BooleanProperty.create("latched");

    /**
     * True for the Release Hook (the bolt): the load turns about the pin only, like a hinge. False
     * for the Crane Hook (the J-hook with a latch, owner 28 November 2026: "one is like a hinge
     * locked, the other is rotating free"): the load hangs from one point and turns freely.
     */
    private final boolean hinged;

    /** Shapes and collision by facing (2D data value), for the bolt [0] and the J-hook [1]. */
    private static final VoxelShape[][] SHAPES = new VoxelShape[2][4];
    private static final VoxelShape[][] COLLISION = new VoxelShape[2][4];
    /** While latched: only the brass block and the collar collide (see getCollisionShape). */
    private static final VoxelShape[] COLLISION_LATCHED = new VoxelShape[4];

    static {
        // Drawn facing east (+x): the brass block on top, the bolt or the hook under it.
        double[][][] outline = {
            {{1, 8, 2, 15, 16, 14}, {3, 0, 5, 13, 8, 11}},
            {{1, 8, 2, 15, 16, 14}, {3, 0, 6, 13, 8, 10}},
        };
        // Real parts: the bolt's housing and jaws with the slot free; the J-hook with its bowl and mouth free.
        double[][][] parts = {
            {{1, 8, 2, 15, 16, 14}, {6, 7, 6, 10, 8, 10}, {3, 4, 5, 13, 7, 11}, {3, 0, 6, 6, 4, 10}, {9.5, 0, 6, 13, 4, 10}},
            {{1, 8, 2, 15, 16, 14}, {6, 7, 6, 10, 8, 10}, {4, 5, 6, 10, 7, 10}, {3, 1, 6, 6, 5, 10}, {4, 0, 6, 12, 2, 10},
                {10, 2, 6, 13, 4, 10}},
        };
        for (int kind = 0; kind < 2; kind++) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                SHAPES[kind][facing.get2DDataValue()] = union(outline[kind], facing);
                COLLISION[kind][facing.get2DDataValue()] = union(parts[kind], facing);
            }
        }
        double[][] latched = {{1, 8, 2, 15, 16, 14}, {6, 7, 6, 10, 8, 10}};
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            COLLISION_LATCHED[facing.get2DDataValue()] = union(latched, facing);
        }
    }

    private static VoxelShape union(double[][] boxes, Direction facing) {
        VoxelShape shape = Shapes.empty();
        for (double[] b : boxes) {
            shape = Shapes.or(shape, turned(b, facing));
        }
        return shape;
    }

    /** The Release Hook (the bolt, hinged). */
    public AutoHookBlock(Properties properties) {
        this(properties, true);
    }

    public AutoHookBlock(Properties properties, boolean hinged) {
        super(properties);
        this.hinged = hinged;
        this.codec = simpleCodec(p -> new AutoHookBlock(p, hinged));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.EAST).setValue(LATCHED, false));
    }

    /** True for the Release Hook (load turns about the pin only), false for the Crane Hook (turns freely). */
    public boolean isHinged() {
        return hinged;
    }


    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LATCHED);
    }

    /** The lamp and the pin face away from the player, the way they look. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[hinged ? 0 : 1][state.getValue(FACING).get2DDataValue()];
    }

    /**
     * The real parts: the ring's top fits into the slot between the jaws. While latched, only the
     * brass block and the collar collide (owner's game test, 28 November 2026: a load held by a hook
     * on a gantry was stiff). On a Create contraption or as a plain block, the held load still
     * collides with the hook (only a hook in its own physics body can turn those contacts off), and
     * the ring caught in the jaws or the bowl was wedged there instead of swinging.
     */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(LATCHED)) {
            return COLLISION_LATCHED[state.getValue(FACING).get2DDataValue()];
        }
        return COLLISION[hinged ? 0 : 1][state.getValue(FACING).get2DDataValue()];
    }

    /**
     * Create's IBE.onRemove lets the block entity's behaviours clean up (the rope end) and lets go
     * of a held eye (AutoHookBlockEntity.remove).
     */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    public Class<AutoHookBlockEntity> getBlockEntityClass() {
        return AutoHookBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends AutoHookBlockEntity> getBlockEntityType() {
        return ModBlockEntities.AUTO_HOOK.get();
    }

    /** A box given for facing east, turned about the block's middle (clockwise from above). */
    private static VoxelShape turned(double[] b, Direction facing) {
        double x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
        return switch (facing) {
            case SOUTH -> box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case WEST -> box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case NORTH -> box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default -> box(x0, y0, z0, x1, y1, z1);
        };
    }

    // ------------------------------------------------------------------ the rope

    /** The rope's shaft: 7 pixels square round the middle (the rope is 4 thick), from 3 below the pull point up. */
    private static final VoxelShape ROPE_SHAFT = Block.box(4.5, AutoHookBlockEntity.ROPE_HEIGHT - 3, 4.5, 11.5, 16, 11.5);
    private static final Map<BlockState, VoxelShape> PHYSICS_SHAPES = new ConcurrentHashMap<>();

    /** The collision shape with the rope's shaft left free (see the class description). */
    @Override
    public VoxelShape getSubLevelCollisionShape(BlockGetter level, BlockState state) {
        return PHYSICS_SHAPES.computeIfAbsent(state, s -> Shapes.join(
            getCollisionShape(s, level, BlockPos.ZERO, CollisionContext.empty()), ROPE_SHAFT, BooleanOp.ONLY_FIRST).optimize());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(SimTags.Items.DESTROYS_ROPE) && level.getBlockEntity(pos) instanceof AutoHookBlockEntity hook
            && hook.getBehavior() != null && hook.getBehavior().isAttached()) {
            if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
                return ItemInteractionResult.SUCCESS;
            }
            return RopeHolderBlock.shearRope(this, level, pos, serverPlayer);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
