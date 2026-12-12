package dev.rawrland.constructionsite.client;

/**
 * The side profile of a bucket, used to draw buckets in code.
 *
 * All numbers are in pixels (1/16 block) for a 1 x 1 bucket; a bigger bucket
 * multiplies the "y" numbers by its height and the "z" numbers by its depth, which
 * are free of each other (owner, 12 December 2026). "z" runs from the open face toward
 * the back, "y" from the underside up.
 *
 * Every edge is level or upright, like Create's own blocks:
 *
 * <pre>
 *   roof  ______________________________
 *        |                              |  back
 *        |  opening                     |
 *        |                         _____|  second step
 *        |                    ____|        first step
 *        |___________________|
 *        floor
 * </pre>
 *
 * The whole bucket stays inside its blocks at the front: the opening lies on
 * the front face of the blocks, and only the teeth stick out past it.
 */
public final class BucketShape {

    /** Where the opening is: the front face of the blocks. Only the teeth reach past it. */
    public static final float OPENING_Z = 0.0F;
    /** Where the floor ends and the first step goes up. */
    public static final float STEP_1_Z = 11.0F;
    /** Height of the first step's underside. Whole pixels, so the frame lines land on the pixel grid (owner, 29 October 2026). */
    public static final float STEP_1_Y = 3.0F;
    /** Where the first step ends and the second goes up. Whole pixels, like STEP_1_Y. */
    public static final float STEP_2_Z = 14.0F;
    /** Height at which the straight back starts. */
    public static final float BACK_START_Y = 5.0F;
    /** Where the back's outer face is. */
    public static final float BACK_Z = 16.0F;
    /** Height of the roof's top. */
    public static final float TOP_Y = 16.0F;

    private BucketShape() {
    }

    /** The edge stops growing at this size; bigger buckets only get more blocks (owner, 11 December 2026). */
    private static final float THICKEST_AT_SIZE = 5.0F;

    /**
     * Wall thickness in pixels for a bucket of the given size (the bigger of its height and depth,
     * owner, 12 December 2026): 2 to 6.
     */
    public static float thickness(float size) {
        return Math.min(size, THICKEST_AT_SIZE) + 1.0F;
    }

    /**
     * How far back the inside of the bucket reaches at a given height, both in
     * pixels of a bucket of the given height and depth. Below the first step the
     * inside ends at the first step, and so on.
     */
    public static float innerBackAt(float y, float height, float depth, boolean square) {
        float t = thickness(Math.max(height, depth));
        if (square) {
            // A door bucket is a square box: its inside reaches to the door at every height.
            return BACK_Z * depth - t;
        }
        if (y < STEP_1_Y * height + t) {
            return STEP_1_Z * depth - t;
        }
        if (y < BACK_START_Y * height + t) {
            return STEP_2_Z * depth - t;
        }
        return BACK_Z * depth - t;
    }
}
