package dev.rawrland.constructionsite.client;


import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.Vec3i;
import org.joml.Quaternionf;
import dev.rawrland.constructionsite.CreateConstructionSite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import dev.rawrland.constructionsite.content.bucket.BucketGroup;
import dev.rawrland.constructionsite.content.bucket.BucketTeeth;
import dev.rawrland.constructionsite.content.bucket.ExcavatorBucketBlockEntity;
import dev.rawrland.constructionsite.compat.aeronautics.client.BucketRopeRendering;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static dev.rawrland.constructionsite.client.BucketShape.BACK_START_Y;
import static dev.rawrland.constructionsite.client.BucketShape.BACK_Z;
import static dev.rawrland.constructionsite.client.BucketShape.OPENING_Z;
import static dev.rawrland.constructionsite.client.BucketShape.STEP_1_Y;
import static dev.rawrland.constructionsite.client.BucketShape.STEP_1_Z;
import static dev.rawrland.constructionsite.client.BucketShape.STEP_2_Z;
import static dev.rawrland.constructionsite.client.BucketShape.TOP_Y;

/**
 * Draws buckets.
 *
 * Bucket blocks have no block model of their own. The anchor block of each
 * bucket (bottom front left; for a single bucket, the block itself) draws the
 * whole bucket in code, in whatever size it has, plus its content.
 *
 * The bucket is made of boxes on the grid (see {@link BucketShape} for its
 * outline), each textured with the mod's own textures, one texture per block
 * of face, as Create's blocks are. Only the teeth reach past the front of the
 * bucket's blocks.
 *
 * All drawing below uses the bucket's own coordinates, in pixels (1/16 block):
 * x runs along the row of teeth, y up from the floor, z from the open face
 * toward the back, all counted from the anchor block's front bottom left corner.
 */
public class ExcavatorBucketRenderer implements BlockEntityRenderer<ExcavatorBucketBlockEntity> {

    private final BlockRenderDispatcher blockRenderer;

    public ExcavatorBucketRenderer(BlockEntityRendererProvider.Context context) {
        this.blockRenderer = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(ExcavatorBucketBlockEntity bucket, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // Never draw for a bucket block that no longer exists. Without this check a
        // broken joined bucket could stay visible as a ghost.
        if (bucket.isRemoved() || bucket.getLevel() == null
            || bucket.getLevel().getBlockEntity(bucket.getBlockPos()) != bucket) {
            return;
        }
        // A rope is drawn by the block that owns it, with Create Aeronautics' own drawing code.
        // For a block without a rope of its own this draws nothing.
        BucketRopeRendering.renderRope(bucket, partialTick, poseStack, bufferSource);
        // In a joined bucket only the anchor block draws.
        if (!bucket.isAnchor()) {
            return;
        }
        int height = bucket.getGroupHeight();
        int depth = bucket.getGroupDepth();
        int width = bucket.getGroupWidth();

        VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        ToolPainter painter = new ToolPainter(buffer, poseStack.last(), BucketGroup.axes(bucket.getBlockState()), packedLight);

        ToolPainter.Material painted =
            ToolPainter.body(bucket.getBlockState().getBlock(), bucket.look().state());
        if (bucket.isDoorBucket()) {
            drawDoorBucket(painter, height, depth, width, painted);
            // As the Dump Body's tailgate: the door hangs plumb, so it opens by the bucket's backward tilt.
            float doorDegrees = Math.min(DOOR_OPEN_DEGREES, Math.max(0.0F, bucket.getDoorAngle()))
                * smooth(bucket.getDoorSwing(partialTick));
            drawDoor(buffer, poseStack, bucket, height, depth, width, painted, doorDegrees, packedLight);
        } else {
            drawBucket(painter, height, depth, width, painted);
        }
        drawRopeRing(painter, bucket, BucketGroup.size(height, depth), width, ToolPainter.plain(ToolPainter.DARK_STEEL));
        drawContent(painter, bucket, height, depth, width);
    }

    /**
     * The empty normal bucket itself, in the given size. Used for placed buckets
     * and for the bucket item (see {@link ToolItemRenderer}), so both always look
     * the same. (No mount any more, owner, 6 December 2026.)
     */
    static void drawBucket(ToolPainter painter, int height, int depth, int width, ToolPainter.Material painted) {
        ToolPainter.Material teeth = ToolPainter.plain(ToolPainter.DARK_STEEL);
        drawBody(painter, height, depth, width * 16.0F, painted);
        drawTeeth(painter, BucketGroup.size(height, depth), width * 16.0F, teeth);
    }

    // ------------------------------------------------------------ door bucket

    /**
     * A door bucket without its door: a square box (floor straight to the back, no steps),
     * open at the front and with a doorway at the back, framed by a ring like the front's.
     * The door itself, filling the whole doorway, is drawn by
     * {@link #drawDoor}, turned about the hinge.
     */
    private static void drawDoorBucket(ToolPainter p, int height, int depth, int width, ToolPainter.Material painted) {
        ToolPainter.Material teeth = ToolPainter.plain(ToolPainter.DARK_STEEL);
        int size = BucketGroup.size(height, depth);
        float t = BucketShape.thickness(size);
        float w = width * 16.0F;
        float open = OPENING_Z * depth;
        float top = TOP_Y * height;
        float back = BACK_Z * depth;
        float in0 = t, in1 = w - t;

        // The ends of the walls: a ring at the opening and one around the doorway.
        p.ring(painted, 2, -1, open, 0, w, 0, top, t);
        p.ring(painted, 2, 1, back, 0, w, 0, top, t);

        // Outside: bottom, roof, side walls.
        p.rect(painted, 1, -1, 0, 0, w, open, back);
        p.rect(painted, 1, 1, top, 0, w, open, back);
        p.rect(painted, 0, -1, 0, open, back, 0, top);
        p.rect(painted, 0, 1, w, open, back, 0, top);

        // Inside: floor, roof, side walls; and the doorway's edges, seen when the door is open.
        p.rect(painted, 1, 1, t, in0, in1, open, back);
        p.rect(painted, 1, -1, top - t, in0, in1, open, back);
        p.rect(painted, 0, 1, in0, open, back, t, top - t);
        p.rect(painted, 0, -1, in1, open, back, t, top - t);

        // Hinges along the top of the doorway, in the pixel in front of the door, as on the Dump
        // Body: one near each end, and one in the middle of every block between. A single-block-wide
        // bucket gets one hinge in the middle.
        ToolPainter.Material hinges = ToolPainter.plain(ToolPainter.DARK_STEEL);
        // Same pixel sizes as the Dump Body's at every bucket height, so the two match (owner, 6 December 2026).
        for (int block = 0; block < width; block++) {
            float middle = width == 1 ? w / 2.0F
                : block == 0 ? in0 + 3.0F : block == width - 1 ? in1 - 3.0F : block * 16.0F + 8.0F;
            p.box(hinges, middle - 2.0F, top - t - 2.5F, back - 1.0F, middle + 2.0F, top - t, back);
        }

        drawTeeth(p, size, w, teeth);
    }

    /**
     * The door of a door bucket, built like the Dump Body's tailgate. It swings out about its top
     * edge at the outer face, where the hinges are.
     *
     * @param degrees how far the door is turned open
     */
    private static void drawDoor(VertexConsumer buffer, PoseStack poseStack, ExcavatorBucketBlockEntity bucket,
                                 int height, int depth, int width, ToolPainter.Material painted, float degrees,
                                 int packedLight) {
        BucketGroup.Axes axes = BucketGroup.axes(bucket.getBlockState());
        float t = BucketShape.thickness(BucketGroup.size(height, depth));
        float w = width * 16.0F;
        float top = TOP_Y * height;
        float back = BACK_Z * depth;
        // The door fills the whole doorway.
        float hingeY = top - t;

        poseStack.pushPose();
        if (degrees > 0.0F) {
            Vec3i right = axes.right().getNormal();
            Vec3i up = axes.up().getNormal();
            Vec3i backward = axes.back().getNormal();
            // The hinge line in block space: the tool's corner, plus hingeY up and the back face back.
            float cx = 0.5F - 0.5F * (right.getX() + up.getX() + backward.getX());
            float cy = 0.5F - 0.5F * (right.getY() + up.getY() + backward.getY());
            float cz = 0.5F - 0.5F * (right.getZ() + up.getZ() + backward.getZ());
            // Like the Dump Body's tailgate: the door turns about its top edge at the outer face,
            // where the hinges are (owner, 6 December 2026).
            float pinY = hingeY;
            float pinZ = back;
            float hx = cx + (up.getX() * pinY + backward.getX() * pinZ) / 16.0F;
            float hy = cy + (up.getY() * pinY + backward.getY() * pinZ) / 16.0F;
            float hz = cz + (up.getZ() * pinY + backward.getZ() * pinZ) / 16.0F;
            // Turn so that the door's lower edge moves out of the back, whichever way the bucket faces.
            Vector3f axis = new Vector3f(right.getX(), right.getY(), right.getZ());
            float angle = (float) Math.toRadians(degrees);
            Vector3f down = new Quaternionf().fromAxisAngleRad(axis, angle)
                .transform(new Vector3f(-up.getX(), -up.getY(), -up.getZ()));
            if (down.dot(backward.getX(), backward.getY(), backward.getZ()) < 0.0F) {
                angle = -angle;
            }
            poseStack.translate(hx, hy, hz);
            poseStack.mulPose(new Quaternionf().fromAxisAngleRad(axis, angle));
            poseStack.translate(-hx, -hy, -hz);
        }
        ToolPainter door = new ToolPainter(buffer, poseStack.last(), axes, packedLight);
        // Built like the Dump Body's tailgate, with its pixel sizes at every bucket height (owner,
        // 6 December 2026): a plate in the bucket's paint 1 pixel back from the outer face (the
        // hinges fill that pixel), a boxed edge along the top and both ends, warning stripes along
        // the bottom, a rib across the middle and one where two blocks meet; edge, stripes and ribs
        // stand half a pixel proud of the plate.
        float x0 = t, x1 = w - t, y0 = t;
        float face = back - 1.0F, proud = back - 0.5F;
        door.box(painted, x0, y0, back - t, x1, hingeY, face);
        door.box(painted, x0, hingeY - 1.5F, face, x1, hingeY, proud);
        door.box(painted, x0, y0 + 2.0F, face, x0 + 1.5F, hingeY - 1.5F, proud);
        door.box(painted, x1 - 1.5F, y0 + 2.0F, face, x1, hingeY - 1.5F, proud);
        door.box(HAZARD.get(), x0, y0, face, x1, y0 + 2.0F, proud);
        float middle = (y0 + 2.0F + hingeY - 1.5F) / 2.0F;
        door.box(painted, x0 + 1.5F, middle - 0.75F, face, x1 - 1.5F, middle + 0.75F, proud);
        for (int block = 1; block < width; block++) {
            float at = block * 16.0F;
            door.box(painted, at - 0.75F, y0 + 2.0F, face, at + 0.75F, hingeY - 1.5F, proud);
        }
        // The inside the same as the outside (owner, 11 December 2026): edge, stripes and ribs stand
        // half a pixel proud of the plate, into the bucket.
        float inner = back - t, innerProud = inner - 0.5F;
        door.box(painted, x0, hingeY - 1.5F, innerProud, x1, hingeY, inner);
        door.box(painted, x0, y0 + 2.0F, innerProud, x0 + 1.5F, hingeY - 1.5F, inner);
        door.box(painted, x1 - 1.5F, y0 + 2.0F, innerProud, x1, hingeY - 1.5F, inner);
        door.box(HAZARD.get(), x0, y0, innerProud, x1, y0 + 2.0F, inner);
        door.box(painted, x0 + 1.5F, middle - 0.75F, innerProud, x1 - 1.5F, middle + 0.75F, inner);
        for (int block = 1; block < width; block++) {
            float at = block * 16.0F;
            door.box(painted, at - 0.75F, y0 + 2.0F, innerProud, at + 0.75F, hingeY - 1.5F, inner);
        }
        poseStack.popPose();
    }

    /** Eases the swing in and out, so the door does not start and stop abruptly. */
    private static float smooth(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    /** The warning stripes along the bottom of a door bucket's door, the Dump Body tailgate's texture. */
    private static final java.util.function.Supplier<ToolPainter.Material> HAZARD = () -> new ToolPainter.Material(
        ToolPainter.sprite(ResourceLocation.fromNamespaceAndPath(CreateConstructionSite.MODID, "block/hazard_stripes")), null);

    /** A door bucket's door never swings further than this from the bucket, in degrees. As the Dump Body. */
    private static final float DOOR_OPEN_DEGREES = 80.0F;

    // ------------------------------------------------------------- the bucket

    /**
     * The shell and the teeth.
     *
     * The shell is drawn as its surfaces, not as boxes: the outside (bottom, the
     * steps, back, roof and the two side walls) and the inside (floor, steps,
     * back, roof and the inner faces of the side walls). Each surface is one
     * connected panel with a frame only around its outer edge, so a big bucket
     * shows big calm plates instead of a grid of blocks. The wall thickness only
     * shows at the opening, as one yellow ring.
     */
    private static void drawBody(ToolPainter p, int height, int depth, float totalWidth, ToolPainter.Material painted) {
        // Up/down follows the height, front to back the depth (owner, 12 December 2026); the edge follows the bigger.
        float t = BucketShape.thickness(BucketGroup.size(height, depth));
        float w = totalWidth;
        float open = OPENING_Z * depth;
        float top = TOP_Y * height;
        float step1Z = STEP_1_Z * depth, step1Y = STEP_1_Y * height;
        float step2Z = STEP_2_Z * depth, backY = BACK_START_Y * height;
        float backZ = BACK_Z * depth;

        // The front of the walls around the opening: one ring with the body's own frame edge, the
        // rim outside and the bevel inside it, its corners from the frame texture's own (owner,
        // 27 November 2026: "the front seems boring"; before, one ring all in the outline colour,
        // and a dark steel lip was tried and dropped the same evening).
        p.ring(painted, 2, -1, open, 0, w, 0, top, t);

        // Outside: bottom, first step (back and underside), second step, back, roof.
        p.rect(painted, 1, -1, 0, 0, w, open, step1Z);
        p.rect(painted, 2, 1, step1Z, 0, w, 0, step1Y);
        p.rect(painted, 1, -1, step1Y, 0, w, step1Z, step2Z);
        p.rect(painted, 2, 1, step2Z, 0, w, step1Y, backY);
        p.rect(painted, 1, -1, backY, 0, w, step2Z, backZ);
        p.rect(painted, 2, 1, backZ, 0, w, backY, top);
        p.rect(painted, 1, 1, top, 0, w, open, backZ);
        // Outside of the side walls: the stepped outline as a grid of cells.
        boolean[][] steps = {{true, true, true}, {false, true, true}, {false, false, true}};
        float[] outerZ = {open, step1Z, step2Z, backZ};
        float[] outerY = {0, step1Y, backY, top};
        p.panel(painted, 0, -1, 0, outerZ, outerY, steps);
        p.panel(painted, 0, 1, w, outerZ, outerY, steps);

        // Inside: floor, first step (front and top), second step, back, roof.
        float in0 = t, in1 = w - t;
        float innerStep1Z = step1Z - t, innerStep2Z = step2Z - t, innerBackZ = backZ - t;
        p.rect(painted, 1, 1, t, in0, in1, open, innerStep1Z);
        p.rect(painted, 2, -1, innerStep1Z, in0, in1, t, step1Y + t);
        p.rect(painted, 1, 1, step1Y + t, in0, in1, innerStep1Z, innerStep2Z);
        p.rect(painted, 2, -1, innerStep2Z, in0, in1, step1Y + t, backY + t);
        p.rect(painted, 1, 1, backY + t, in0, in1, innerStep2Z, innerBackZ);
        p.rect(painted, 2, -1, innerBackZ, in0, in1, backY + t, top - t);
        p.rect(painted, 1, -1, top - t, in0, in1, open, innerBackZ);
        // Inside of the side walls.
        float[] innerZ = {open, innerStep1Z, innerStep2Z, innerBackZ};
        float[] innerY = {t, step1Y + t, backY + t, top - t};
        p.panel(painted, 0, 1, in0, innerZ, innerY, steps);
        p.panel(painted, 0, -1, in1, innerZ, innerY, steps);
    }

    /** The row of teeth in front of the floor, the same on both kinds of bucket; by the bucket's size. */
    private static void drawTeeth(ToolPainter p, int height, float totalWidth, ToolPainter.Material teeth) {
        float w = totalWidth;
        float open = OPENING_Z;
        float edge = BucketShape.thickness(height);

        // Teeth in front of the floor: a thicker base and a thinner tip each.
        // They are the only part of the bucket that reaches past the front of its blocks.
        // Spread evenly: every gap is the same, and half a gap is left at each edge of a block,
        // so the gap between the teeth of two neighbouring blocks is the same again.
        int perBlock = BucketTeeth.perBlock(height);
        // How far the teeth reach forward: they stop growing at one block (owner, 11 December 2026).
        float l = BucketTeeth.lengthScale(height);
        // How wide and thick they are: they stop growing at 10 pixels wide.
        float t = BucketTeeth.toothScale(height);
        int blocksWide = Math.round(w / 16.0F);
        for (int block = 0; block < blocksWide; block++) {
            for (int tooth = 0; tooth < perBlock; tooth++) {
                float x = BucketTeeth.toothLeft(block, tooth, height);
                p.box(teeth, x, 0, open - 2.5F * l, x + 2.0F * t, 1.5F * t, open, ToolPainter.BACK);
                // The base's back is hidden by the floor's front edge, but from 3 high on the base stands
                // taller than that edge: close the strip above it, or the open tooth shows from inside.
                if (1.5F * t > edge) {
                    p.rect(teeth, 2, 1, open, x, x + 2.0F * t, edge, 1.5F * t);
                }
                p.box(teeth, x + 0.25F * t, 0.2F * t, open - 4.0F * l, x + 1.75F * t, 0.9F * t, open - 2.5F * l,
                    ToolPainter.BACK);
            }
        }
    }

    // ---------------------------------------------------------- the rope ring

    /** A small steel ring standing on every tooth that has a rope tied to it. */
    private static void drawRopeRing(ToolPainter p, ExcavatorBucketBlockEntity bucket, int height, int width,
                                     ToolPainter.Material steel) {
        // The ring stands on a tooth, so it grows with the teeth, not with the bucket.
        float s = BucketTeeth.toothScale(height);
        for (int column = 0; column < width; column++) {
            ExcavatorBucketBlockEntity hook = bucket.getHookBlock(column);
            if (hook == null || !showsRing(hook)) {
                continue;
            }
            float x = BucketTeeth.ringX(column, width, height);
            float y = BucketTeeth.ringY(height);
            float z = BucketTeeth.ringZ(height);
            // Two posts and a bar across them, around the ring's middle point.
            float half = 0.75F * s;
            float bar = 0.3F * s;
            float depth = 0.25F * s;
            float foot = 0.7F * s;
            float top = y + 0.6F * s;
            p.box(steel, x - half, foot, z - depth, x - half + bar, top, z + depth);
            p.box(steel, x + half - bar, foot, z - depth, x + half, top, z + depth);
            p.box(steel, x - half, top - bar, z - depth, x + half, top, z + depth);
        }
    }

    /**
     * True if a ring is drawn on this block's tooth: a rope is tied to it, or, in a Ponder
     * scene, the scene shows a rope tied to it. Create Aeronautics' own Ponder scenes mark a
     * shown rope the same way: the rope holder's renderAttached on a virtual block entity.
     */
    private static boolean showsRing(ExcavatorBucketBlockEntity hook) {
        if (hook.hasRope()) {
            return true;
        }
        return BucketRopeRendering.showsRopeInPonder(hook);
    }

    // ------------------------------------------------------------ the content

    /**
     * A level surface across the inside of the bucket. It rises from the floor
     * toward the roof as the bucket fills, and reaches from the opening back to
     * the inside of the back or of the step at that height. A front face at the
     * opening, from the floor up to the surface, makes the load look solid.
     *
     * The faces are cut into tiles one block in size, on the same grid as the
     * bucket's own textures. Each tile shows the texture of one stored block, so
     * nothing is stretched and a mixed load looks mixed. If there are more stored
     * blocks than tiles, the most recently picked up ones are shown.
     */
    private void drawContent(ToolPainter p, ExcavatorBucketBlockEntity bucket, int height, int depth, int width) {
        // What the bucket holds, oldest first.
        List<ExcavatorBucketBlockEntity> filled = new ArrayList<>();
        for (ExcavatorBucketBlockEntity member : bucket.getGroupMembers()) {
            if (member.getStoredState() != null) {
                filled.add(member);
            }
        }
        if (filled.isEmpty()) {
            return;
        }
        filled.sort(Comparator.comparingLong(ExcavatorBucketBlockEntity::getPickedUpAt)
            .thenComparingLong(member -> member.getBlockPos().asLong()));
        int stored = filled.size();
        float fill = Math.min(1.0F, stored / (float) bucket.getGroupCapacity());

        float t = BucketShape.thickness(BucketGroup.size(height, depth));
        // The surface's height: a hair above the floor when nearly empty, a hair under the roof when full,
        // so it never lies exactly on a face of the bucket.
        float bottom = t;
        float room = TOP_Y * height - 2.0F * t;
        float surfaceY = bottom + 0.05F + fill * (room - 0.15F);
        float frontZ = OPENING_Z * depth + 0.05F;
        float backZ = BucketShape.innerBackAt(surfaceY, height, depth, bucket.isDoorBucket());

        // Tiles of the surface: one column per block of width, rows on the 16-pixel grid along z.
        int firstRow = (int) Math.floor(frontZ / 16.0F);
        int lastRow = (int) Math.ceil(backZ / 16.0F) - 1;
        int rows = Math.max(1, lastRow - firstRow + 1);
        int tiles = width * rows;
        BlockState[] tileContent = new BlockState[tiles];

        // Give each of the most recent blocks a tile. A block keeps its tile while
        // newer ones arrive, and the tiles are visited in a scattered order, so the
        // surface looks mixed and does not reshuffle with every new block.
        int step = scatterStep(tiles);
        for (int rank = Math.max(0, stored - tiles); rank < stored; rank++) {
            int tile = (int) (((long) rank * step) % tiles);
            tileContent[tile] = filled.get(rank).getStoredState();
        }
        // Fewer blocks than tiles: repeat what is there.
        for (int tile = 0; tile < tiles; tile++) {
            if (tileContent[tile] == null) {
                tileContent[tile] = filled.get(tile % stored).getStoredState();
            }
        }

        float totalWidth = width * 16.0F;
        for (int column = 0; column < width; column++) {
            // The outermost columns are narrower, because the side walls take up room.
            float x0 = Math.max(column * 16.0F, t);
            float x1 = Math.min((column + 1) * 16.0F, totalWidth - t);

            // The level surface, row by row.
            for (int row = 0; row < rows; row++) {
                float z0 = Math.max((firstRow + row) * 16.0F, frontZ);
                float z1 = Math.min((firstRow + row + 1) * 16.0F, backZ);
                p.face(contentSprite(tileContent[column * rows + row]), 1, 1, surfaceY, x0, x1, z0, z1);
            }

            // The front face at the opening, in 16-pixel rows from the floor up.
            int frontRows = (int) Math.ceil(surfaceY / 16.0F);
            for (int row = 0; row < frontRows; row++) {
                float y0 = Math.max(row * 16.0F, bottom);
                float y1 = Math.min((row + 1) * 16.0F, surfaceY);
                BlockState state = tileContent[column * rows + (row % rows)];
                p.face(contentSprite(state), 2, -1, frontZ, x0, x1, y0, y1);
            }
        }
    }

    /** The main texture of a block: the one also used for its break particles. */
    private TextureAtlasSprite contentSprite(BlockState state) {
        return blockRenderer.getBlockModelShaper().getParticleIcon(state);
    }

    /** A step size that visits every tile exactly once before repeating, in a scattered order. */
    private static int scatterStep(int tiles) {
        for (int candidate : new int[] {7, 5, 11, 13, 3}) {
            if (candidate < tiles && greatestCommonDivisor(candidate, tiles) == 1) {
                return candidate;
            }
        }
        return 1;
    }

    private static int greatestCommonDivisor(int a, int b) {
        return b == 0 ? a : greatestCommonDivisor(b, a % b);
    }

    // ------------------------------------------------- telling the game what to draw

    /** NeoForge asks for the space the drawing takes up. Generous on purpose. */
    public AABB getRenderBoundingBox(ExcavatorBucketBlockEntity bucket) {
        AABB box = new AABB(bucket.getBlockPos()).inflate(bucket.isJoined() ? 12.0 : 1.5);
        // A rope reaches far beyond the bucket. The block that owns it has to cover it.
        AABB rope = ownedRopeBounds(bucket);
        if (rope != null) {
            box = box.minmax(rope.inflate(3.0));
        }
        return box;
    }

    /** A block that owns a rope is drawn even when the block itself is out of view, or the rope would vanish. */
    @Override
    public boolean shouldRenderOffScreen(ExcavatorBucketBlockEntity bucket) {
        return ownedRopeBounds(bucket) != null;
    }

    @Override
    public boolean shouldRender(ExcavatorBucketBlockEntity bucket, Vec3 cameraPos) {
        return ownedRopeBounds(bucket) != null || BlockEntityRenderer.super.shouldRender(bucket, cameraPos);
    }

    /**
     * The space taken by the rope this block owns in the player's game, or null.
     * Of a rope's two ends, one owns it.
     */
    private static AABB ownedRopeBounds(ExcavatorBucketBlockEntity bucket) {
        return BucketRopeRendering.ownedRopeBounds(bucket);
    }
}
