package dev.rawrland.constructionsite.content.tool;

import dev.rawrland.constructionsite.content.bucket.BucketGroup;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The hitboxes of the drawn tools (Excavator Bucket, Dump Body, Bulldozer Blade), so that they
 * match what is drawn (owner, 12 December 2026). A tool is described once as boxes in its own
 * pixels, as its renderer draws it; each block gets the part of those boxes that lies inside it,
 * turned the way the tool faces. Parts outside every block, such as the bucket's teeth, get none.
 *
 * The results are kept, as Minecraft asks for a block's shape very often.
 */
public final class ToolShapes {

    /** Shapes already worked out, by everything they depend on. */
    private static final Map<List<Object>, VoxelShape> CACHE = new ConcurrentHashMap<>();

    /** Enough for many tools of every size; past this the cache starts over. */
    private static final int CACHE_LIMIT = 20000;

    private ToolShapes() {
    }

    /** Something that lists a tool's boxes: x0, y0, z0, x1, y1, z1 in the tool's pixels. */
    public interface Boxes {
        List<float[]> boxes();
    }

    /**
     * The hitbox of one block of a tool.
     *
     * @param key   everything the tool's boxes depend on (kind, size, settings); the cell and axes are added
     * @param boxes the tool's boxes, only asked for when the shape is not known yet
     * @param right the tool's own directions: x of its pixels runs along {@code right}, y along
     *              {@code up}, z along {@code back}, from its anchor block's lowest corner
     * @param cell  this block's place in the tool, counted from the anchor along right, up and back
     */
    public static VoxelShape part(List<Object> key, Boxes boxes, BucketGroup.Axes axes, int[] cell) {
        List<Object> full = List.of(key, axes.right(), axes.up(), axes.back(), cell[0], cell[1], cell[2]);
        VoxelShape known = CACHE.get(full);
        if (known != null) {
            return known;
        }
        if (CACHE.size() > CACHE_LIMIT) {
            CACHE.clear();
        }
        VoxelShape shape = build(boxes.boxes(), axes, cell);
        CACHE.put(full, shape);
        return shape;
    }

    private static VoxelShape build(List<float[]> boxes, BucketGroup.Axes axes, int[] cell) {
        Vec3i r = axes.right().getNormal();
        Vec3i u = axes.up().getNormal();
        Vec3i b = axes.back().getNormal();
        VoxelShape shape = Shapes.empty();
        for (float[] box : boxes) {
            // The part of the box inside this block, in the block's own 0 to 1, in the tool's directions.
            double a0 = clamp((box[0] - cell[0] * 16.0) / 16.0);
            double a1 = clamp((box[3] - cell[0] * 16.0) / 16.0);
            double b0 = clamp((box[1] - cell[1] * 16.0) / 16.0);
            double b1 = clamp((box[4] - cell[1] * 16.0) / 16.0);
            double c0 = clamp((box[2] - cell[2] * 16.0) / 16.0);
            double c1 = clamp((box[5] - cell[2] * 16.0) / 16.0);
            if (a1 - a0 < 1.0E-4 || b1 - b0 < 1.0E-4 || c1 - c0 < 1.0E-4) {
                continue;
            }
            // Turned into the world's directions about the block's middle.
            double[] p = world(a0, b0, c0, r, u, b);
            double[] q = world(a1, b1, c1, r, u, b);
            shape = Shapes.or(shape, Shapes.box(Math.min(p[0], q[0]), Math.min(p[1], q[1]), Math.min(p[2], q[2]),
                Math.max(p[0], q[0]), Math.max(p[1], q[1]), Math.max(p[2], q[2])));
        }
        return shape.optimize();
    }

    private static double[] world(double a, double b, double c, Vec3i r, Vec3i u, Vec3i back) {
        double x = 0.5 + (a - 0.5) * r.getX() + (b - 0.5) * u.getX() + (c - 0.5) * back.getX();
        double y = 0.5 + (a - 0.5) * r.getY() + (b - 0.5) * u.getY() + (c - 0.5) * back.getY();
        double z = 0.5 + (a - 0.5) * r.getZ() + (b - 0.5) * u.getZ() + (c - 0.5) * back.getZ();
        return new double[] {x, y, z};
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** A box in the tool's pixels. */
    public static float[] box(float x0, float y0, float z0, float x1, float y1, float z1) {
        return new float[] {x0, y0, z0, x1, y1, z1};
    }
}
