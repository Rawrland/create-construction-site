package dev.rawrland.constructionsite.content.bucket;

import static dev.rawrland.constructionsite.client.BucketShape.BACK_START_Y;
import static dev.rawrland.constructionsite.client.BucketShape.BACK_Z;
import static dev.rawrland.constructionsite.client.BucketShape.STEP_1_Y;
import static dev.rawrland.constructionsite.client.BucketShape.STEP_1_Z;
import static dev.rawrland.constructionsite.client.BucketShape.STEP_2_Z;
import static dev.rawrland.constructionsite.client.BucketShape.TOP_Y;
import static dev.rawrland.constructionsite.content.tool.ToolShapes.box;

import dev.rawrland.constructionsite.client.BucketShape;
import dev.rawrland.constructionsite.content.tool.ToolShapes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Excavator Bucket's hitbox, the same shape as drawn (owner, 12 December 2026): floor, steps,
 * back, roof and side walls. The open front has none; a door bucket's door has one while it is
 * shut and none while it stands open to let the load out (owner, 13 December 2026). The teeth
 * stick out past the block, where a block cannot have a hitbox. The load has one too, where it is
 * drawn: from the floor up to its level surface (owner, 13 December 2026).
 */
final class BucketHitbox {

    private BucketHitbox() {
    }

    static VoxelShape of(BlockGetter level, BlockPos pos, ExcavatorBucketBlockEntity bucket, BlockState state) {
        int height = bucket.getGroupHeight();
        int depth = bucket.getGroupDepth();
        int width = bucket.getGroupWidth();
        boolean door = bucket.isDoorBucket();
        // Only the anchor block knows whether the door stands open.
        boolean doorOpen = door && level.getBlockEntity(pos.offset(bucket.getAnchorOffset()))
            instanceof ExcavatorBucketBlockEntity anchor && anchor.isDoorOpen();
        int stored = bucket.getGroupStoredCount();
        int capacity = Math.max(1, height * depth * width);
        BucketGroup.Axes axes = BucketGroup.axes(state);
        BlockPos toAnchor = bucket.getAnchorOffset();
        int[] cell = {-BucketGroup.along(toAnchor, axes.right()), -BucketGroup.along(toAnchor, axes.up()),
            -BucketGroup.along(toAnchor, axes.back())};
        return ToolShapes.part(List.of("bucket", height, depth, width, door, doorOpen, stored),
            () -> boxes(height, depth, width, door, doorOpen, stored, capacity), axes, cell);
    }

    /** As ExcavatorBucketRenderer draws it: the shell between the outer and the inner faces. */
    private static List<float[]> boxes(int height, int depth, int width, boolean door, boolean doorOpen,
                                       int stored, int capacity) {
        float t = BucketShape.thickness(BucketGroup.size(height, depth));
        float w = width * 16.0F;
        float top = TOP_Y * height;
        float back = BACK_Z * depth;
        List<float[]> boxes = new ArrayList<>();
        if (stored > 0) {
            // The load, as ExcavatorBucketRenderer draws it: a level surface that rises with the fill,
            // reaching back to the inside of the back or of the step at each height.
            float fill = Math.min(1.0F, stored / (float) capacity);
            float surface = t + 0.05F + fill * (top - 2.0F * t - 0.15F);
            if (door) {
                boxes.add(box(t, t, 0, w - t, surface, back - t));
            } else {
                float step1Y = STEP_1_Y * height + t, backY = BACK_START_Y * height + t;
                boxes.add(box(t, t, 0, w - t, surface, STEP_1_Z * depth - t));
                if (surface > step1Y) {
                    boxes.add(box(t, step1Y, STEP_1_Z * depth - t, w - t, surface, STEP_2_Z * depth - t));
                }
                if (surface > backY) {
                    boxes.add(box(t, backY, STEP_2_Z * depth - t, w - t, surface, back - t));
                }
            }
        }
        // The roof and the two side walls' tops are the same for both kinds.
        boxes.add(box(0, top - t, 0, w, top, back));
        if (door) {
            // A square box with the door at the back: floor, roof and side walls, and the door while it is shut.
            boxes.add(box(0, 0, 0, w, t, back));
            boxes.add(box(0, 0, 0, t, top, back));
            boxes.add(box(w - t, 0, 0, w, top, back));
            if (!doorOpen) {
                boxes.add(box(t, t, back - t, w - t, top - t, back));
            }
            return boxes;
        }
        float step1Z = STEP_1_Z * depth, step1Y = STEP_1_Y * height;
        float step2Z = STEP_2_Z * depth, backY = BACK_START_Y * height;
        // Floor, first step (riser and shelf), second step, and the back.
        boxes.add(box(0, 0, 0, w, t, step1Z));
        boxes.add(box(0, 0, step1Z - t, w, step1Y + t, step1Z));
        boxes.add(box(0, step1Y, step1Z - t, w, step1Y + t, step2Z));
        boxes.add(box(0, step1Y, step2Z - t, w, backY + t, step2Z));
        boxes.add(box(0, backY, step2Z - t, w, backY + t, back));
        boxes.add(box(0, backY, back - t, w, top, back));
        // The side walls follow the stepped outline.
        for (float[] x : new float[][] {{0, t}, {w - t, w}}) {
            boxes.add(box(x[0], 0, 0, x[1], top, step1Z));
            boxes.add(box(x[0], step1Y, step1Z, x[1], top, step2Z));
            boxes.add(box(x[0], backY, step2Z, x[1], top, back));
        }
        return boxes;
    }
}
