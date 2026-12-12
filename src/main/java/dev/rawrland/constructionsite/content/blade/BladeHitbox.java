package dev.rawrland.constructionsite.content.blade;

import static dev.rawrland.constructionsite.content.tool.ToolShapes.box;

import dev.rawrland.constructionsite.content.bucket.BucketGroup;
import dev.rawrland.constructionsite.content.tool.ToolShapes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Bulldozer Blade's hitbox, the same shape as drawn (owner, 12 December 2026): cutting edge,
 * plate, lip, end plates, ribs and the mount behind it.
 */
final class BladeHitbox {

    /** The same sizes as BulldozerBladeRenderer, for a 1-high blade, in pixels. */
    private static final float EDGE_DEPTH = 3.0F;
    private static final float EDGE_TOP = 4.0F;
    private static final float PLATE_BACK = 5.0F;
    private static final float LIP_BOTTOM = 12.0F;
    private static final float END_PLATE = 1.0F;
    private static final float RIB_DEPTH = 1.0F;

    private BladeHitbox() {
    }

    static VoxelShape of(BulldozerBladeBlockEntity blade, BlockState state) {
        int height = blade.getGroupHeight();
        int width = blade.getGroupWidth();
        BladeMount mount = blade.getMount();
        BucketGroup.Axes axes = BladeGroup.axes(state);
        BlockPos toAnchor = blade.getAnchorOffset();
        int[] cell = {-BucketGroup.along(toAnchor, axes.right()), -BucketGroup.along(toAnchor, axes.up()), 0};
        return ToolShapes.part(List.of("blade", height, width, mount),
            () -> boxes(height, width, mount), axes, cell);
    }

    private static List<float[]> boxes(int height, int width, BladeMount mount) {
        float s = height;
        // A blade is one block deep, however high: its depth grows only up to twice its 1-high size.
        float d = Math.min(s, 2.0F);
        float w = width * 16.0F;
        float end = END_PLATE * s;
        float plateBack = PLATE_BACK * d;
        List<float[]> boxes = new ArrayList<>();
        boxes.add(box(end, 0, 0, w - end, EDGE_TOP * s, EDGE_DEPTH * d));
        boxes.add(box(end, EDGE_TOP * s, EDGE_DEPTH * d, w - end, LIP_BOTTOM * s, plateBack));
        boxes.add(box(end, LIP_BOTTOM * s, 0, w - end, 16.0F * s, EDGE_DEPTH * d));
        boxes.add(box(0, 0, 0, end, 16.0F * s, plateBack));
        boxes.add(box(w - end, 0, 0, w, 16.0F * s, plateBack));
        float ribHalf = 0.75F * s;
        for (int block = 0; block < width; block++) {
            float middle = block * 16.0F + 8.0F;
            boxes.add(box(middle - ribHalf, EDGE_TOP * s, plateBack, middle + ribHalf, LIP_BOTTOM * s,
                plateBack + RIB_DEPTH * d));
        }
        if (mount != BladeMount.NONE) {
            // The beam along the whole width, and the two push arms to the back of the block.
            float middle = 8.0F * s;
            float beamBack = plateBack + 1.5F * d;
            boxes.add(box(0, middle - 2.0F * s, plateBack, w, middle + 2.0F * s, beamBack));
            float span = mount == BladeMount.CENTRE ? 16.0F : w;
            float spanStart = (w - span) * 0.5F;
            float inset = Math.min(3.5F * s, span * 0.2F);
            float armWidth = Math.min(1.5F * s, span * 0.12F);
            for (float x : new float[] {spanStart + inset, spanStart + span - inset - armWidth}) {
                boxes.add(box(x, middle - 1.6F * s, beamBack, x + armWidth, middle + 1.6F * s, 16.0F));
            }
        }
        return boxes;
    }
}
