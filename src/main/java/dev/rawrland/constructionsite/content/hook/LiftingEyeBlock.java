package dev.rawrland.constructionsite.content.hook;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Lifting Eye (add-auto-hook): the lifting point of a load. A thick polished iron ring on a
 * dark steel plate (owner, 27 November 2026), placed on any face of a block like a lever. Placed on
 * a part before it is assembled into a physics body (Create Aeronautics), a Release Hook can latch
 * onto it and lift that body here.
 *
 * The block does nothing by itself: the hook looks for eyes near its mouth. Like the warning lamps
 * it stays where it was put, also on a vehicle.
 */
public class LiftingEyeBlock extends FaceAttachedHorizontalDirectionalBlock {

    public static final MapCodec<LiftingEyeBlock> CODEC = simpleCodec(LiftingEyeBlock::new);

    /** How far the ring's inside top stands out from the face the eye sits on, in pixels. */
    public static final double CONTACT_HEIGHT = 10.0;

    /** Shapes by face (floor, wall, ceiling) and facing (2D data value). */
    private static final VoxelShape[][] SHAPES = new VoxelShape[3][4];
    /**
     * Collision shapes, the same way: the plate, the feet and the ring's parts, with the ring's
     * opening free, so a held load bumps against its hook instead of passing through it
     * (owner, 28 November 2026), and the hook's bottom fits through the ring.
     */
    private static final VoxelShape[][] COLLISION = new VoxelShape[3][4];
    /** The parts on the floor, facing north (the model's boxes). */
    private static final double[][] PARTS = {
        {1, 0, 3, 15, 1, 14}, {2, 1, 6, 6, 3, 11}, {10, 1, 6, 14, 3, 11},
        {3, 3, 7, 5, 9, 10}, {11, 3, 7, 13, 9, 10},
        {4, 9, 7, 6, 11, 10}, {10, 9, 7, 12, 11, 10}, {6, 10, 7, 10, 12, 10},
    };

    static {
        // As for facing north: the ring's opening looks north and south. On the floor the plate lies
        // at the bottom; on a wall facing north the eye sits on the wall to its south (z = 16) and
        // stands out to the north; on a ceiling it hangs down.
        double[] floor = {1, 0, 3, 15, 12, 14};
        double[] wall = {1, 3, 4, 15, 14, 16};
        double[] ceiling = {1, 4, 3, 15, 16, 14};
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            int i = facing.get2DDataValue();
            SHAPES[0][i] = turned(floor, facing);
            SHAPES[1][i] = turned(wall, facing);
            SHAPES[2][i] = turned(ceiling, facing);
            for (int face = 0; face < 3; face++) {
                VoxelShape shape = net.minecraft.world.phys.shapes.Shapes.empty();
                for (double[] part : PARTS) {
                    shape = net.minecraft.world.phys.shapes.Shapes.or(shape, turned(onFace(part, face), facing));
                }
                COLLISION[face][i] = shape;
            }
        }
    }

    public LiftingEyeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACE, AttachFace.FLOOR).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[faceIndex(state)][state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISION[faceIndex(state)][state.getValue(FACING).get2DDataValue()];
    }

    /**
     * A floor box (facing north) laid on a face the way the block states turn the model: on a wall
     * (on the wall to the south, standing out north) y becomes z' = 16 - y and z becomes y' = z; on a
     * ceiling it is turned upside down and half way round (x' = 16 - x, y' = 16 - y).
     */
    private static double[] onFace(double[] b, int face) {
        return switch (face) {
            case 1 -> new double[] {b[0], b[2], 16 - b[4], b[3], b[5], 16 - b[1]};
            case 2 -> new double[] {16 - b[3], 16 - b[4], b[2], 16 - b[0], 16 - b[1], b[5]};
            default -> b;
        };
    }

    /** Stays put on anything, also on vehicles where the block behind it may be part of a contraption. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    /** The way the eye stands out from the face it sits on. */
    public static Direction outward(BlockState state) {
        return switch (state.getValue(FACE)) {
            case FLOOR -> Direction.UP;
            case CEILING -> Direction.DOWN;
            case WALL -> state.getValue(FACING);
        };
    }

    /**
     * The way through the ring's opening (either way along it): the hook's bottom has to pass
     * through here. On a floor or ceiling the eye's facing; on a wall straight up, as the ring then
     * stands out sideways with its opening looking up and down.
     */
    public static Vec3 openingAxis(BlockState state) {
        if (state.getValue(FACE) == AttachFace.WALL) {
            return new Vec3(0, 1, 0);
        }
        Direction facing = state.getValue(FACING);
        return new Vec3(facing.getStepX(), 0, facing.getStepZ());
    }

    /**
     * Where a hook holds the eye: the middle of the ring's inside top, in the coordinates of the
     * level the block is in (on a physics body: its plot).
     */
    public static Vec3 contactPoint(BlockPos pos, BlockState state) {
        Direction out = outward(state);
        // From the middle of the face it sits on, CONTACT_HEIGHT pixels outward.
        double along = CONTACT_HEIGHT / 16.0 - 0.5;
        return pos.getCenter().add(out.getStepX() * along, out.getStepY() * along, out.getStepZ() * along);
    }

    private static int faceIndex(BlockState state) {
        return switch (state.getValue(FACE)) {
            case FLOOR -> 0;
            case WALL -> 1;
            case CEILING -> 2;
        };
    }

    /** A box given for facing north, turned about the block's middle to face the given way. */
    private static VoxelShape turned(double[] b, Direction facing) {
        double x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
        return switch (facing) {
            case EAST -> box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case SOUTH -> box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case WEST -> box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default -> box(x0, y0, z0, x1, y1, z1);
        };
    }
}
