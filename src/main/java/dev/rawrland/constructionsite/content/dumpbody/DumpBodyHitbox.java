package dev.rawrland.constructionsite.content.dumpbody;

import static dev.rawrland.constructionsite.content.tool.ToolShapes.box;

import dev.rawrland.constructionsite.content.bucket.BucketGroup;
import dev.rawrland.constructionsite.content.tool.ToolShapes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Dump Body's hitbox, the same shape as drawn (owner, 12 December 2026): floor, corner stakes,
 * top rails and walls. The top is open; a tailgate has a hitbox while it is shut and none while
 * it is open. A block that holds load also has the load's hitbox, where it is drawn: inside the
 * walls and above the floor (owner, 13 December 2026).
 */
final class DumpBodyHitbox {

    /** The same sizes as DumpBodyRenderer: floor plate, stakes and walls, top rail, in pixels. */
    private static final float FLOOR = 2.0F;
    private static final float POST = 3.0F;
    private static final float RAIL = 3.0F;

    /** A dump body always faces the world's directions. */
    private static final BucketGroup.Axes AXES = new BucketGroup.Axes(Direction.EAST, Direction.UP, Direction.SOUTH);

    private DumpBodyHitbox() {
    }

    static VoxelShape of(BlockGetter level, BlockPos pos, DumpBodyBlockEntity body, BlockState state) {
        int sx = body.getSizeX();
        int sy = body.getSizeY();
        int sz = body.getSizeZ();
        // Only the anchor block knows which gate stands open.
        Direction open = level.getBlockEntity(pos.offset(body.getAnchorOffset())) instanceof DumpBodyBlockEntity anchor
            ? anchor.getOpenSide() : null;
        // Only a side that may open can stand open.
        Direction openGate = open != null && open.getAxis().isHorizontal() && DumpBodyBlock.mayOpen(state, open) ? open : null;
        BlockPos toAnchor = body.getAnchorOffset();
        int[] cell = {-toAnchor.getX(), -toAnchor.getY(), -toAnchor.getZ()};
        boolean loaded = body.getStoredState() != null;
        return ToolShapes.part(List.of("dump_body", sx, sy, sz, openGate == null ? "shut" : openGate, loaded),
            () -> boxes(sx, sy, sz, openGate, loaded), AXES, cell);
    }

    private static List<float[]> boxes(int sx, int sy, int sz, Direction openGate, boolean loaded) {
        float w = sx * 16.0F;
        float h = sy * 16.0F;
        float d = sz * 16.0F;
        List<float[]> boxes = new ArrayList<>();
        boxes.add(box(0, 0, 0, w, FLOOR, d));
        if (loaded) {
            // The whole inside; only this block's part of it is kept, which is where its load is drawn.
            boxes.add(box(POST, FLOOR, POST, w - POST, h, d - POST));
        }
        for (float[] c : new float[][] {{0, 0}, {w - POST, 0}, {0, d - POST}, {w - POST, d - POST}}) {
            boxes.add(box(c[0], FLOOR, c[1], c[0] + POST, h, c[1] + POST));
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            float length = side.getAxis() == Direction.Axis.Z ? w : d;
            // The top rail always; below it the wall, or the tailgate while it is shut.
            boxes.add(sideBox(side, h - RAIL, h, w, d, POST, length - POST));
            if (side != openGate) {
                boxes.add(sideBox(side, FLOOR, h - RAIL, w, d, POST, length - POST));
            }
        }
        return boxes;
    }

    /** A box on one side, from its outer face to the stakes' depth, between along0 and along1. */
    private static float[] sideBox(Direction side, float y0, float y1, float w, float d, float along0, float along1) {
        return switch (side) {
            case NORTH -> box(along0, y0, 0, along1, y1, POST);
            case SOUTH -> box(along0, y0, d - POST, along1, y1, d);
            case WEST -> box(0, y0, along0, POST, y1, along1);
            default -> box(w - POST, y0, along0, w, y1, along1);
        };
    }
}
