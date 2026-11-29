package dev.rawrland.constructionsite.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.content.boom.BoomGroup;
import dev.rawrland.constructionsite.content.boom.TelescopicBoomBlock;
import dev.rawrland.constructionsite.content.boom.TelescopicBoomBlockEntity;
import dev.rawrland.constructionsite.content.tool.ToolPaint;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a telescopic boom (add-telescopic-boom). The front block draws the whole boom: the outer
 * section over all its blocks, the inner sections sliding out of it, and the head at the tip.
 * Each inner section is 2 pixels thinner than the one around it (triple 16, 14 and 12 pixels across,
 * double 16 and 14) and always reaches 2 pixels back into it, so no gap shows when it is out.
 *
 * The look (owner, 11 November 2026: "it looks so flat", like the Liebherr): every part is a plated
 * bar of a base material (use-plated-textures: Brass Plating or its paint, Dark Steel Plating), with
 * the platings' edges drawn by PlatedSurface, the outer section's
 * last 2 pixels are a dark steel collar, and the tip is a short head as wide as the outer section.
 * The inner sections have a dark collar at their front too, each mouth has slide pads, and the
 * head is all dark steel (owner, 14 November 2026: "still a bit boring"); the triple boom's head has
 * hazard stripes on its sides (owner, 15 November 2026).
 * The outer section and the head are a full block wide (owner, 11 November 2026).
 * Retracted, the front is stepped: outer section and collar, then (triple boom) 2 pixels of the
 * middle section, then the head. The middle section goes out first, then the inner one.
 *
 * Both ends, the back face of the rearmost block and the head's front, are a framed socket with
 * the boom's shaft end in it, turning with the rotation (owner's example: a Create casing's shaft
 * socket). The rearmost block of the shaft's column draws its own shaft end, the front block
 * everything else.
 *
 * A boom 2 x 2 wide is drawn the same, twice as big every way (32, 28 and 24 pixels across); only
 * the shaft's column has the sockets, the rest of its ends are plain (owner, 11 November 2026).
 */
public class TelescopicBoomRenderer implements BlockEntityRenderer<TelescopicBoomBlockEntity> {

    private static final float PX = 1.0F / 16F;
    // Half widths of a boom 1 wide: 16, 14 and 12 pixels across, each section 2 pixels thinner
    // than the one around it (owner, 14 November 2026; before: 16, 15 and 14).
    private static final float OUTER_HALF = 8.0F * PX;
    private static final float MIDDLE_HALF = 7.0F * PX;
    private static final float INNER_HALF = 6.0F * PX;
    /** The collar: the outer section's last 2 pixels, in dark steel, flush with it. */
    private static final float COLLAR_LENGTH = 2.0F * PX;
    /** The head at the tip: as wide as the outer section, 3 pixels long. */
    private static final float HEAD_LENGTH = 3.0F * PX;
    /** How much of the middle section shows in front of the collar, retracted (triple boom). */
    private static final float STEP = 2.0F * PX;
    /** How far a section always reaches back into the one around it, so no gap shows when it is out. */
    private static final float OVERLAP = 2.0F * PX;
    /** The shaft sockets: an opening 6 pixels across (half width in pixels), 2 pixels deep. */
    private static final float OPENING = 3.0F;
    private static final float SOCKET_DEPTH = 2.0F * PX;
    /** The rim round the opening, in the face's outline colour: 1 pixel wide (half width in pixels). */
    private static final float RIM = 4.0F;
    /** The slide pads: 4 pixels wide, standing 1 pixel out of the mouth. */
    private static final float PAD_HALF = 2.0F * PX;
    private static final float PAD_OUT = 1.0F * PX;

    private static final int[] PLAIN = {255, 255, 255};

    public TelescopicBoomRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TelescopicBoomBlockEntity boom, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = boom.getLevel();
        if (level == null || boom.isRemoved()) {
            return;
        }
        BoomGroup.Boom group = BoomGroup.get(level, boom.getBlockPos());
        if (group == null) {
            return;
        }
        TelescopicBoomBlockEntity anchor = level.getBlockEntity(group.anchor()) instanceof TelescopicBoomBlockEntity be
            ? be : null;
        if (anchor == null) {
            return;
        }
        Direction facing = group.facing();
        int length = group.length();
        int shaftCorner = group.size() >= 2 ? anchor.shaftCorner() : 0;
        BlockPos shaftFront = group.front(shaftCorner);
        BlockPos shaftRear = group.rear(shaftCorner);

        // The shaft end in the back socket, turning with the rotation coming in.
        if (shaftRear.equals(boom.getBlockPos())) {
            shaftEnd(boom, facing.getOpposite(), Vec3.ZERO, true, poseStack, bufferSource, packedLight);
        }
        if (anchor != boom) {
            return;
        }

        int s = group.size();
        Vec3 dir = Vec3.atLowerCornerOf(facing.getNormal());
        Vec3 across = Vec3.atLowerCornerOf(BoomGroup.right(facing).getNormal())
            .add(Vec3.atLowerCornerOf(BoomGroup.up(facing).getNormal()));
        // In a Ponder scene the boom does not tick: it slides as the scene tells it, by Ponder's clock.
        float out = boom.isPonder() ? boom.ponderOffset(clock(level), partialTick) : boom.renderOffset(partialTick);
        Vec3 front = new Vec3(0.5, 0.5, 0.5).add(across.scale(0.5 * (s - 1))).add(dir.scale(0.5));
        Vec3 rear = front.subtract(dir.scale(length));
        Vec3 shaftOffset = Vec3.atLowerCornerOf(shaftFront.subtract(boom.getBlockPos()));
        Vec3 shaftFrontFace = new Vec3(0.5, 0.5, 0.5).add(shaftOffset).add(dir.scale(0.5));

        HydraulicCylinderRenderer.Prism prism = new HydraulicCylinderRenderer.Prism(
            bufferSource.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS)),
            poseStack.last(), dir, packedLight);
        // The base materials (use-plated-textures): the sections in Brass Plating, or Brass Plating
        // of the boom's paint (owner, 22 November 2026); collars, head and the head's socket in dark
        // steel. Drawn at any size, so the 2 x 2 boom needs nothing of its own: the frame stays 2
        // pixels, the fill repeats.
        DyeColor paint = ToolPaint.of(boom.getBlockState().getBlock());
        ToolPainter.Material brass = ToolPainter.body(paint);
        ToolPainter.Material steel = ToolPainter.framed(ToolPainter.DARK_STEEL);
        TextureAtlasSprite hole = steel.fill();

        float outerHalf = OUTER_HALF * s;
        float middleHalf = MIDDLE_HALF * s;
        float innerHalf = INNER_HALF * s;
        float head = HEAD_LENGTH * s;
        float collarLength = COLLAR_LENGTH * s;
        float overlap = OVERLAP * s;

        // Positions along the boom, measured from the front face of the boom's front blocks.
        float headFront = out;
        float innerFront = headFront - head;
        float outerFront;
        float innerBack;
        float middleMouth = Float.NaN;
        if (boom.sections() >= 3) {
            outerFront = -(head + STEP * s);  // the collar's front
            float middleFront = TelescopicBoomBlockEntity.middleOut(out, length) - head;
            middleMouth = middleFront;
            float middleBack = Math.min(middleFront - (length - head), outerFront - overlap);
            innerBack = Math.min(innerFront - (length - 4 * PX * s), middleFront - overlap);
            // The middle section, with a dark collar at its front like the outer one.
            prism.plated(at(front, dir, middleBack), at(front, dir, middleFront - collarLength), middleHalf, brass,
                PLAIN, false, false, false);
            prism.plated(at(front, dir, middleFront - collarLength), at(front, dir, middleFront), middleHalf,
                steel, PLAIN, false, true, false);
        } else {
            outerFront = -head;
            // The double boom's inner section is as wide as the triple's middle one: 14 pixels.
            innerHalf = middleHalf;
            innerBack = Math.min(innerFront - (length - head), outerFront - overlap);
        }
        // Outer section, then its collar (end to end, so their sides do not lie in one spot), the
        // inner section and the head.
        // The outer section block by block: the first block at the back has an edge across its sides.
        double outerLength = length + outerFront - collarLength;
        for (int block = 0; block < Math.ceil(outerLength); block++) {
            Vec3 from = rear.add(dir.scale(block));
            Vec3 to = rear.add(dir.scale(Math.min(outerLength, block + 1)));
            prism.plated(from, to, outerHalf, brass, PLAIN, false, false, block == 0);
        }
        prism.plated(at(front, dir, outerFront - collarLength), at(front, dir, outerFront), outerHalf,
            steel, PLAIN, false, true, false);
        // The inner section, with a dark collar just behind the head (seen when it is out).
        prism.plated(at(front, dir, innerBack), at(front, dir, innerFront - collarLength), innerHalf, brass,
            PLAIN, false, false, false);
        prism.plated(at(front, dir, innerFront - collarLength), at(front, dir, innerFront), innerHalf,
            steel, PLAIN, false, false, false);
        // The head: dark steel; on the triple boom its sides in hazard stripes (a pattern, so a
        // texture of its own), to tell it from the double. Its back face framed dark steel.
        if (boom.sections() >= 3) {
            prism.draw(at(front, dir, innerFront), at(front, dir, headFront), outerHalf,
                sprite("boom_head_hazard_" + 16 * s), hole, PLAIN, false, false);
            prism.plateCap(at(front, dir, innerFront), outerHalf, steel, dir.scale(-1), PLAIN);
        } else {
            prism.plated(at(front, dir, innerFront), at(front, dir, headFront), outerHalf, steel, PLAIN,
                true, false, false);
        }
        // Slide pads at each section's mouth, where the next section slides out. Only with room in
        // front of the mouth: while the head sits right at it (pulled in), they would stick into the
        // head and flicker in its surface (owner, 14 November 2026: "clipping").
        float padOut = PAD_OUT * s;
        if (outerFront + padOut <= innerFront + 1.0E-4F) {
            pads(prism, at(front, dir, outerFront), outerHalf, middleHalf, s, hole);
        }
        if (!Float.isNaN(middleMouth) && middleMouth + padOut <= innerFront + 1.0E-4F) {
            pads(prism, at(front, dir, middleMouth), middleHalf, INNER_HALF * s, s, hole);
        }

        // The two ends: a framed socket with the shaft end in it (2 wide: in the shaft's column only).
        Vec3 rearSocket = shaftFrontFace.subtract(dir.scale(length));
        Vec3 headSocket = at(shaftFrontFace, dir, headFront);
        prism.socketFace(rear, outerHalf, rearSocket, -1, brass, RIM, OPENING, SOCKET_DEPTH, hole, PLAIN);
        prism.socketFace(at(front, dir, headFront), outerHalf, headSocket, 1, steel, RIM, OPENING, SOCKET_DEPTH,
            hole, PLAIN);

        // The tip's shaft turns only while the rotation passes through to it.
        TelescopicBoomBlockEntity shaftBlock = level.getBlockEntity(shaftFront) instanceof TelescopicBoomBlockEntity be
            ? be : boom;
        BlockState rearState = level.getBlockState(shaftRear);
        boolean turning = rearState.getBlock() instanceof TelescopicBoomBlock
            && rearState.getValue(TelescopicBoomBlock.THROUGH) && rearState.getValue(TelescopicBoomBlock.SHAFT);
        shaftEnd(shaftBlock, facing, shaftOffset.add(dir.scale(out)), turning, poseStack, bufferSource, packedLight);
    }

    /**
     * Four dark steel slide pads at a section's mouth, top, bottom and both sides: they fill the
     * gap to the next section and stand out 1 pixel in front of the mouth.
     */
    private static void pads(HydraulicCylinderRenderer.Prism prism, Vec3 mouth, float surface, float next, int s,
                             TextureAtlasSprite texture) {
        float w = PAD_HALF * s;
        double t = PAD_OUT * s;
        prism.block(mouth, -w, next, w, surface, 0, t, texture, PLAIN);
        prism.block(mouth, -w, -surface, w, -next, 0, t, texture, PLAIN);
        prism.block(mouth, next, -w, surface, w, 0, t, texture, PLAIN);
        prism.block(mouth, -surface, -w, -next, w, 0, t, texture, PLAIN);
    }

    private static Vec3 at(Vec3 front, Vec3 dir, float along) {
        return front.add(dir.scale(along));
    }

    /** Half a Create shaft from the block's middle to a face, shifted along the boom; turning or not. */
    private static void shaftEnd(TelescopicBoomBlockEntity boom, Direction face, Vec3 shift, boolean turning,
                                 PoseStack poseStack, MultiBufferSource bufferSource, int light) {
        SuperByteBuffer shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, boom.getBlockState(), face);
        poseStack.pushPose();
        poseStack.translate(shift.x, shift.y, shift.z);
        if (turning) {
            KineticBlockEntityRenderer.standardKineticRotationTransform(shaft, boom, light);
        } else {
            KineticBlockEntityRenderer.kineticRotationTransform(shaft, boom, face.getAxis(), 0, light);
        }
        shaft.renderInto(poseStack, bufferSource.getBuffer(RenderType.solid()));
        poseStack.popPose();
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
            .apply(ResourceLocation.fromNamespaceAndPath(CreateConstructionSite.MODID, "block/" + name));
    }

    /** The clock a boom's Ponder slide runs on: Ponder's own ticks in a scene, else game time. */
    public static long clock(Level level) {
        return BulldozerBladeRenderer.clock(level);
    }

    /** The boom reaches far beyond its front block: back over its blocks and out to its full reach. */
    public AABB getRenderBoundingBox(TelescopicBoomBlockEntity boom) {
        return new AABB(boom.getBlockPos()).inflate(boom.length() * 3.0 + 3.0);
    }

    @Override
    public boolean shouldRenderOffScreen(TelescopicBoomBlockEntity boom) {
        return true;
    }
}
